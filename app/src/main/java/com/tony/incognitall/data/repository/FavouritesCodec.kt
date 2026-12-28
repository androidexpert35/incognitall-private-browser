package com.tony.incognitall.data.repository

import com.tony.incognitall.domain.model.Favourite
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** Binary form of the favourites: version, count, then address and title of each. */
internal object FavouritesCodec {
    private const val VERSION = 1

    fun encode(favourites: List<Favourite>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(VERSION)
            output.writeInt(favourites.size)
            for (favourite in favourites) {
                output.writeText(favourite.url)
                output.writeText(favourite.title)
            }
        }
        return bytes.toByteArray()
    }

    /** @throws IOException for a form this version does not know, such as one of a newer app. */
    fun decode(bytes: ByteArray): List<Favourite> =
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            if (input.readInt() != VERSION) throw IOException("Unknown favourites version")
            List(input.readSize()) { Favourite(url = input.readText(), title = input.readText()) }
        }

    // Not writeUTF: it fails above 64 KB, and an address can be longer.
    private fun DataOutputStream.writeText(text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readText(): String =
        ByteArray(readSize()).also(::readFully).toString(Charsets.UTF_8)

    /** A size can never exceed what is left to read. */
    private fun DataInputStream.readSize(): Int =
        readInt().also { if (it !in 0..available()) throw IOException("Damaged favourites") }
}
