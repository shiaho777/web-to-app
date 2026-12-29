package com.webtoapp.core.desktopbuilder

import android.graphics.Bitmap
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object WindowsIcon {
    private const val SIZE = 256
    private const val PIXELS = SIZE * SIZE
    private const val DIB_SIZE = 40 + PIXELS * 4 + PIXELS / 8

    fun replace(executable: File, icon: Bitmap) {
        RandomAccessFile(executable, "rw").use { pe ->
            fun uint(offset: Long): Long {
                pe.seek(offset)
                return Integer.reverseBytes(pe.readInt()).toLong() and 0xffffffffL
            }

            fun ushort(offset: Long): Int {
                pe.seek(offset)
                return java.lang.Short.reverseBytes(pe.readShort()).toInt() and 0xffff
            }

            val header = uint(60)
            require(ushort(0) == 0x5a4d && uint(header) == 0x4550L && ushort(header + 4) == 0x8664)
            val optional = header + 24
            require(ushort(optional) == 0x20b && uint(optional + 108) >= 5)
            require(uint(optional + 144) == 0L && uint(optional + 148) == 0L)
            val sections = optional + ushort(header + 20)
            val count = ushort(header + 6)
            require(count in 1..96)
            fun offset(rva: Long, length: Long): Long {
                repeat(count) { index ->
                    val section = sections + 40L * index
                    val delta = rva - uint(section + 12)
                    if (delta >= 0 && delta + length <= uint(section + 16)) {
                        val address = uint(section + 20) + delta
                        require(address + length <= pe.length())
                        return address
                    }
                }
                error("PE resource outside section")
            }

            val size = uint(optional + 132)
            val base = offset(uint(optional + 128), size)
            fun child(relative: Long, id: Int?, directory: Boolean): Long {
                require(relative + 16 <= size)
                val node = base + relative
                val named = ushort(node + 12)
                val ids = ushort(node + 14)
                require(relative + 16 + 8L * (named + ids) <= size)
                if (id == null) require(named == 0 && ids == 1)
                val entry = (0 until ids).map { node + 16 + 8L * (named + it) }
                    .single { id == null || uint(it) == id.toLong() }
                val value = uint(entry + 4)
                require((value >= 0x80000000L) == directory)
                return (value and 0x7fffffffL).also { require(it + 16 <= size) }
            }

            val icons = child(0, 3, true)
            val language = child(icons, null, true)
            val data = base + child(language, null, false)
            require(uint(data + 4) == DIB_SIZE.toLong())
            val dib = offset(uint(data), DIB_SIZE.toLong())
            require(uint(dib) == 40L && uint(dib + 4) == SIZE.toLong() && uint(dib + 8) == SIZE * 2L)
            require(ushort(dib + 14) == 32 && uint(dib + 16) == 0L)
            val pixels = IntArray(PIXELS)
            icon.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
            val bitmap = ByteBuffer.allocate(DIB_SIZE - 40).order(ByteOrder.LITTLE_ENDIAN)
            for (y in 0 until SIZE) {
                for (x in 0 until SIZE) {
                    val color = pixels[(SIZE - 1 - y) * SIZE + x]
                    bitmap.putInt(color)
                    if (color ushr 24 == 0) {
                        val mask = PIXELS * 4 + (y * SIZE + x) / 8
                        bitmap.put(mask, (bitmap.get(mask).toInt() or (128 shr (x % 8))).toByte())
                    }
                }
            }
            pe.seek(dib + 40)
            pe.write(bitmap.array())
        }
    }
}
