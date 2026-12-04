package com.melondr.cheats

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.CRC32

sealed class Item
class CheatItem(val name: String, val note: String?, val codes: String) : Item()
class FolderItem(val name: String, val allowedOn: String?, val items: MutableList<Item>) : Item()
class GameNode(val name: String, val gameId: String, val date: String?, val items: MutableList<Item>)

object CheatDb {

    /** Lê o cheats.xml em streaming e devolve só os jogos cujo gameId passa em keep(). */
    fun readGames(input: InputStream, keep: (GameNode) -> Boolean): List<GameNode> {
        val p = Xml.newPullParser()
        p.setInput(input, "UTF-8")
        val out = ArrayList<GameNode>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "game") {
                val g = readGame(p)
                if (keep(g)) out.add(g)
            }
            ev = p.next()
        }
        return out
    }

    private fun readGame(p: XmlPullParser): GameNode {
        var name = ""
        var id = ""
        var date: String? = null
        val items = mutableListOf<Item>()
        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && p.name == "game") break
            if (ev != XmlPullParser.START_TAG) continue
            when (p.name) {
                "name" -> name = p.nextText().trim()
                "gameid" -> id = p.nextText().trim()
                "date" -> date = p.nextText().trim()
                "cheat" -> items.add(readCheat(p))
                "folder" -> items.add(readFolder(p))
                else -> skip(p)
            }
        }
        return GameNode(name, id, date, items)
    }

    private fun readCheat(p: XmlPullParser): CheatItem {
        var name = ""
        var note: String? = null
        var codes = ""
        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && p.name == "cheat") break
            if (ev != XmlPullParser.START_TAG) continue
            when (p.name) {
                "name" -> name = p.nextText().trim()
                "note" -> note = p.nextText().trim()
                "codes" -> codes = p.nextText().trim()
                else -> skip(p)
            }
        }
        return CheatItem(name, note, codes)
    }

    private fun readFolder(p: XmlPullParser): FolderItem {
        var name = ""
        var allowedOn: String? = null
        val items = mutableListOf<Item>()
        while (true) {
            val ev = p.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            if (ev == XmlPullParser.END_TAG && p.name == "folder") break
            if (ev != XmlPullParser.START_TAG) continue
            when (p.name) {
                "name" -> name = p.nextText().trim()
                "allowedon" -> allowedOn = p.nextText().trim()
                "cheat" -> items.add(readCheat(p))
                "folder" -> items.add(readFolder(p))
                else -> skip(p)
            }
        }
        return FolderItem(name, allowedOn, items)
    }

    private fun skip(p: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    /** Mantém só os cheats marcados (identidade), descartando pastas vazias. */
    fun prune(items: List<Item>, sel: Set<Item>): List<Item> = items.mapNotNull { item ->
        when (item) {
            is CheatItem -> if (item in sel) item else null
            is FolderItem -> {
                val kids = prune(item.items, sel)
                if (kids.isEmpty()) null else FolderItem(item.name, item.allowedOn, kids.toMutableList())
            }
        }
    }

    fun write(games: List<GameNode>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<codelist>\n")
        sb.append("\t<name>melondr-cheats export</name>\n")
        for (g in games) {
            sb.append("\t<game>\n")
            tag(sb, "\t\t", "name", g.name)
            tag(sb, "\t\t", "gameid", g.gameId)
            g.date?.let { tag(sb, "\t\t", "date", it) }
            writeItems(sb, g.items, "\t\t")
            sb.append("\t</game>\n")
        }
        sb.append("</codelist>\n")
        return sb.toString()
    }

    private fun writeItems(sb: StringBuilder, items: List<Item>, ind: String) {
        for (item in items) {
            when (item) {
                is CheatItem -> {
                    sb.append(ind).append("<cheat>\n")
                    tag(sb, "$ind\t", "name", item.name)
                    item.note?.let { tag(sb, "$ind\t", "note", it) }
                    tag(sb, "$ind\t", "codes", item.codes)
                    sb.append(ind).append("</cheat>\n")
                }
                is FolderItem -> {
                    sb.append(ind).append("<folder>\n")
                    tag(sb, "$ind\t", "name", item.name)
                    item.allowedOn?.let { tag(sb, "$ind\t", "allowedon", it) }
                    writeItems(sb, item.items, "$ind\t")
                    sb.append(ind).append("</folder>\n")
                }
            }
        }
    }

    private fun tag(sb: StringBuilder, ind: String, name: String, value: String) {
        sb.append(ind).append('<').append(name).append('>')
            .append(esc(value))
            .append("</").append(name).append(">\n")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

object RomInfo {
    /**
     * Mesmo cálculo do melonDS Android (Crc32.compute sobre os primeiros 0x200 bytes):
     * é o CRC32 do cabeçalho, sem a inversão final do zlib. Devolve (checksum hex maiúsculo, código de 4 chars).
     */
    fun scan(input: InputStream): Pair<String, String> {
        val header = ByteArray(0x200)
        var read = 0
        while (read < header.size) {
            val n = input.read(header, read, header.size - read)
            if (n < 0) break
            read += n
        }
        val crc = CRC32()
        crc.update(header, 0, read)
        val melonChecksum = (crc.value xor 0xFFFFFFFFL)
        val hex = String.format("%08X", melonChecksum)
        val code = String(header, 12, 4, Charsets.US_ASCII)
        return hex to code
    }
}

object Exporter {
    /** Salva em Download/melonDS-cheats/<name> via MediaStore (sem permissão extra no Android 10+). */
    fun saveToDownloads(ctx: Context, name: String, text: String): String {
        val resolver = ctx.contentResolver
        val dir = "Download/melonDS-cheats/"
        val coll = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        resolver.delete(
            coll,
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(name, dir)
        )

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/xml")
            put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(coll, values) ?: error("MediaStore insert falhou")
        resolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("não abriu o arquivo de saída")
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return dir + name
    }
}
