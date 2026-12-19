package wiki.ecohub.ecoitems.api.dialog

/** A configured dialog screen (Paper 1.21.7 and later). */
interface Dialog {
    /** The dialog's id. */
    val id: String

    /** The title, formatted. */
    val title: String

    /** The body lines, formatted. */
    val body: List<String>

    /** Whether pressing escape closes the dialog. */
    val canCloseWithEscape: Boolean
}
