package wiki.ecohub.ecoitems.items.ui

import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.pack.service.PackFeature
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.player.giveOrDrop
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.builder.ItemStackBuilder
import wiki.ecohub.game.sound.PlayableSound
import wiki.ecohub.modules.menus.helper.addCustomSlots
import wiki.ecohub.modules.menus.helper.addPageChanger
import wiki.ecohub.modules.menus.component.ConfigButton
import wiki.ecohub.modules.menus.component.PagedAreaComponent
import wiki.ecohub.modules.menus.component.addComponent
import wiki.ecohub.modules.menus.component.addPagedArea
import wiki.ecohub.modules.menus.component.closeButton
import wiki.ecohub.modules.menus.helper.getConfigItem
import wiki.ecohub.modules.menus.helper.getGUIRows
import wiki.ecohub.modules.menus.helper.getSlotLocations
import wiki.ecohub.modules.menus.helper.menu
import wiki.ecohub.modules.menus.menu.Menu
import wiki.ecohub.modules.menus.menu.MenuBuilder
import wiki.ecohub.modules.menus.page.PageChanger
import wiki.ecohub.modules.menus.helper.setMask
import wiki.ecohub.modules.menus.helper.slot
import wiki.ecohub.modules.menus.slot.Slot
import wiki.ecohub.modules.menus.slot.getSlotArea

/**
 * The /ecoitems gui. Folders under items/ are categories: with more than one,
 * the GUI opens on a category menu and each folder is a sub-menu; with none,
 * it's the flat item list.
 *
 * In `itemFolders`: Item id to folder path relative to items/ ("" at the root).
 *
 * In `frame`: The shared shell: title, mask, page changers, close button, custom slots.
 *
 * In `frame`: A locked-model swaps in when there's no page to turn to;
 * without one the button hides at the first/last page.
 */
class ItemsMenu(
    private val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val pack: () -> PackFeature?
) {
    // Swapped on reload, read by whichever thread opens the GUI.
    @Volatile
    private lateinit var mainMenu: Menu

    @Volatile
    private var categoryMenus = emptyMap<String, Menu>()

    private data class Category(val path: String, val name: String, val items: List<EcoItem>)

    fun reload() {
        val folders = itemFolders()
        val grouped = items.all()
            .filterNot { it.excludeFromGui }
            .sortedBy { it.id.key }
            .groupBy { folders[it.id.key].orEmpty() }

        if (grouped.size <= 1) {
            categoryMenus = emptyMap()
            mainMenu = itemListMenu(
                grouped.values.firstOrNull().orEmpty(),
                plugin.configYml.getFormattedString("items-gui.title"),
                showBack = false
            )
            return
        }

        val categories = grouped.entries
            .map { (path, items) -> Category(path, categoryName(path), items) }
            .sortedBy { it.name }

        categoryMenus = categories.associate { category ->
            category.path to itemListMenu(
                category.items,
                plugin.configYml.getFormattedString("items-gui.category-title")
                    .replace(oldValue = "%category%", newValue = category.name),
                showBack = true
            )
        }

        mainMenu = menu(plugin.configYml.getGUIRows("items-gui")) {
            frame(plugin.configYml.getFormattedString("items-gui.title"))

            addPagedArea(CategoryPane(categories))
        }
    }

    fun open(player: Player) = mainMenu.open(player)

    private fun openCategory(player: Player, path: String) {
        categoryMenus[path]?.open(player)
    }

    private fun itemFolders(): Map<String, String> {
        val root = plugin.dataFolder.resolve("items")
        if (!root.isDirectory) {
            return emptyMap()
        }

        return root.walkTopDown()
            .filter { it.isFile && it.extension == "yml" && !it.name.startsWith("_") }
            .associate {
                it.nameWithoutExtension to it.parentFile.relativeTo(root).invariantSeparatorsPath
            }
    }

    private fun categoryName(path: String): String {
        if (path.isEmpty()) {
            return plugin.configYml.getFormattedString("items-gui.root-category-name")
        }

        return path.substringAfterLast('/')
            .split('_', '-')
            .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    }

    private fun itemListMenu(items: List<EcoItem>, plainTitle: String, showBack: Boolean): Menu =
        menu(plugin.configYml.getGUIRows("items-gui")) {
            frame(plainTitle)

            addPagedArea(ItemScrollPane(items))

            if (showBack) {
                addComponent(
                    ConfigButton(
                        plugin.configYml.getSubsection("items-gui.back-button"),
                        enabledByDefault = false,
                        itemModifier = { item ->
                            pack()?.decorateGuiItem(
                                item,
                                plugin.configYml.getStringOrNull("items-gui.back-button.model")
                            ) ?: item
                        }
                    ) { player, _, _, _ -> mainMenu.open(player) }
                )
            }
        }

    private fun MenuBuilder.frame(plainTitle: String) {
        val background = plugin.configYml.getString("items-gui.background.glyph")
            .takeIf { plugin.configYml.getBool("items-gui.background.enabled") }
        setTitle(pack()?.decorateGuiTitle(title = plainTitle, glyphId = background) ?: plainTitle)

        setMask(plugin.configYml, "items-gui")

        val pageSound = PlayableSound.create(plugin.configYml.getSubsection("items-gui.page-change.sound"))
        for (direction in PageChanger.Direction.entries) {
            val name = direction.name.lowercase()
            val path = "items-gui.page-change.$name"
            val fallback = plugin.configYml.getSubsection(path).getConfigItem()
            val active = pack()?.decorateGuiItem(
                fallback,
                plugin.configYml.getStringOrNull("$path.model")
            ) ?: fallback

            val locked = plugin.configYml.getStringOrNull("$path.locked-model")?.let {
                pack()?.decorateGuiItem(fallback.clone(), it)
            }

            for (location in plugin.configYml.getSlotLocations(path)) {
                addPageChanger(
                    direction = direction,
                    active = active,
                    inactive = locked,
                    sound = pageSound,
                    row = location.row,
                    column = location.column
                )
            }
        }

        addComponent(
            closeButton(
                plugin.configYml.getSubsection("items-gui.close-button"),
                enabledByDefault = false,
                itemModifier = { item ->
                    pack()?.decorateGuiItem(
                        item,
                        plugin.configYml.getStringOrNull("items-gui.close-button.model")
                    ) ?: item
                }
            )
        )

        addCustomSlots(plugin.configYml, "items-gui")
    }

    private inner class CategoryPane(private val categories: List<Category>) :
        PagedAreaComponent<Category>(plugin.configYml.getSlotArea("items-gui.item-area")) {
        private val empty = slot(Items.lookup(plugin.configYml.getString("items-gui.empty-item")))

        override fun getEntries(player: Player, menu: Menu) = categories

        override fun getEmptySlot(player: Player, menu: Menu) = empty

        override fun getEntrySlot(player: Player, menu: Menu, entry: Category): Slot {
            val icon = ItemStackBuilder(entry.items.first().itemStack)
                .setDisplayName(
                    plugin.configYml.getFormattedString("items-gui.category-item.name")
                        .replace(oldValue = "%category%", newValue = entry.name)
                )
                .addLoreLines(
                    plugin.configYml.getFormattedStrings("items-gui.category-item.lore").map {
                        it.replace(oldValue = "%count%", newValue = entry.items.size.toString())
                    }
                )
                .build()

            return slot(icon) {
                onLeftClick { event, _ -> openCategory(event.whoClicked as Player, entry.path) }
            }
        }
    }

    private inner class ItemScrollPane(private val shown: List<EcoItem>) :
        PagedAreaComponent<EcoItem>(plugin.configYml.getSlotArea("items-gui.item-area")) {
        private val empty = slot(Items.lookup(plugin.configYml.getString("items-gui.empty-item")))

        override fun getEntries(player: Player, menu: Menu) = shown

        override fun getEmptySlot(player: Player, menu: Menu) = empty

        override fun getEntrySlot(player: Player, menu: Menu, entry: EcoItem): Slot =
            slot(entry.itemStack) {
                onLeftClick { event, _ ->
                    val itemStack = entry.itemStack
                    itemStack.amount = 1

                    (event.whoClicked as Player).giveOrDrop(itemStack)
                }
            }
    }
}
