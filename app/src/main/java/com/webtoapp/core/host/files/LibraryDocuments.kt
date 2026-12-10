package com.webtoapp.core.host.files

import java.io.FileNotFoundException

internal data class LibraryDocument(val id: String, val area: LibraryArea? = null, val entry: LibraryEntry? = null) {
    val directory get() = entry?.directory != false
}

internal class LibraryDocuments(private val library: ManagedFileLibrary) {
    companion object {
        const val ROOT = "library"
        fun areaId(area: LibraryArea?): String = area?.let { "area/${it.name}" } ?: ROOT
    }

    fun resolve(id: String): LibraryDocument {
        if (id == ROOT) return LibraryDocument(ROOT)
        if (id.startsWith("area/")) {
            val area = LibraryArea.entries.firstOrNull { areaId(it) == id } ?: throw FileNotFoundException(id)
            return LibraryDocument(id, area)
        }
        val entry = library.entryForDocument(id)
        return LibraryDocument(id, entry.area, entry)
    }

    fun children(parent: LibraryDocument): List<LibraryDocument> {
        if (!parent.directory) throw FileNotFoundException(parent.id)
        if (parent.area == null) return LibraryArea.entries.map { LibraryDocument(areaId(it), it) }
        return library.list(parent.area, parent.entry?.file).map { LibraryDocument(library.documentKey(it), it.area, it) }
    }

    fun path(document: LibraryDocument): List<String> = buildList {
        add(ROOT)
        document.area?.let { add(areaId(it)) }
        document.entry?.let { entry ->
            val parents = generateSequence(entry.file, library::parentFolder).toList().asReversed()
            for (file in parents) add(library.documentKey(library.entry(file)))
        }
    }

    fun isChild(parentId: String, childId: String): Boolean {
        val child = resolve(childId)
        return parentId != childId && parentId in path(child)
    }
}
