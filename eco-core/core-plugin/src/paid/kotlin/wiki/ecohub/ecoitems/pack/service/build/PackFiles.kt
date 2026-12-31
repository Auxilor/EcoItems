package wiki.ecohub.ecoitems.pack.service.build

import java.io.File
import java.util.zip.ZipFile

object PackFiles {
    /** All files in a pack folder or zip as raw path -> bytes. */
    fun read(pack: File): Map<String, ByteArray> {
        if (!pack.isDirectory) {
            return readZip(pack)
        }

        return pack.walkTopDown().filter { it.isFile }
            .associate { file -> file.relativeTo(pack).invariantSeparatorsPath to file.readBytes() }
    }

    private fun readZip(pack: File): Map<String, ByteArray> = ZipFile(pack).use { zip ->
        zip.entries().asSequence().filterNot { it.isDirectory }
            .associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
    }
}
