package com.melondr.cheats

import android.app.Activity
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        private const val REQ_DB = 1
        private const val REQ_ROM = 2
        private const val KEY_DB = "db_uri"
    }

    private val io = Executors.newSingleThreadExecutor()
    private val selected: MutableSet<Item> = Collections.newSetFromMap(IdentityHashMap())
    private var matches: List<GameNode> = emptyList()
    private var dbUri: Uri? = null
    private var romCrc: String? = null
    private var romCode: String? = null
    private var romName: String = ""

    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        val btnDb = Button(this).apply {
            text = "1. Escolher cheats.xml"
            setOnClickListener { pickFile(REQ_DB) }
        }
        val btnRom = Button(this).apply {
            text = "2. Escolher ROM"
            setOnClickListener { pickFile(REQ_ROM) }
        }
        val btnExport = Button(this).apply {
            text = "3. Exportar selecionados"
            setOnClickListener { export(false) }
        }
        val btnAll = Button(this).apply {
            text = "Exportar todos"
            setOnClickListener { export(true) }
        }
        status = TextView(this).apply {
            text = "Escolha o cheats.xml e a ROM."
            setPadding(0, 24, 0, 24)
        }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        root.addView(btnDb)
        root.addView(btnRom)
        search = EditText(this).apply { hint = "Buscar por nome" }
        root.addView(search)
        root.addView(Button(this).apply {
            text = "Buscar"
            setOnClickListener { loadMatches() }
        })
        root.addView(status)
        root.addView(btnExport)
        root.addView(btnAll)
        root.addView(list)
        setContentView(ScrollView(this).apply { addView(root) })

        getPreferences(MODE_PRIVATE).getString(KEY_DB, null)?.let {
            dbUri = Uri.parse(it)
            status.text = "cheats.xml salvo. Escolha a ROM."
        }
    }

    private fun pickFile(req: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
        startActivityForResult(i, req)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_DB -> {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                    // alguns provedores não permitem permissão persistente; o uso atual funciona
                }
                dbUri = uri
                getPreferences(MODE_PRIVATE).edit().putString(KEY_DB, uri.toString()).apply()
                status.text = "cheats.xml escolhido. Escolha a ROM."
                if (romCrc != null) loadMatches()
            }
            REQ_ROM -> loadRom(uri)
        }
    }

    private fun loadRom(uri: Uri) {
        status.text = "Calculando CRC da ROM..."
        io.execute {
            try {
                val (crc, code) = contentResolver.openInputStream(uri)!!.use { RomInfo.scan(it) }
                val name = displayName(uri)
                runOnUiThread {
                    romCrc = crc
                    romCode = code
                    romName = name
                    search.setText(name.substringBefore(" (").substringBeforeLast('.'))
                    loadMatches()
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Erro ao ler a ROM: ${e.message}" }
            }
        }
    }

    /** Roda no thread de UI: prepara os dados e delega a leitura do XML para io. */
    private fun loadMatches() {
        val db = dbUri
        val crc = romCrc
        val code = romCode
        if (db == null) {
            status.text = "Escolha o cheats.xml primeiro."
            return
        }
        if (crc == null || code == null) return

        val query = search.text.toString().trim().lowercase()
        status.text = "Procurando cheats no cheats.xml..."
        io.execute {
            try {
                val found = contentResolver.openInputStream(db)!!.use { stream ->
                    CheatDb.readGames(stream) { g ->
                        g.gameId.split(" ").getOrNull(1).equals(crc, ignoreCase = true) ||
                            g.gameId.startsWith("$code ") ||
                            (query.isNotEmpty() && g.name.lowercase().contains(query))
                    }
                }
                val exact = found.filter { it.gameId.split(" ").getOrNull(1).equals(crc, ignoreCase = true) }
                val sameCode = found.filter { g -> g !in exact && g.gameId.startsWith("$code ") }
                val byName = found.filter { g -> g !in exact && g !in sameCode }
                runOnUiThread {
                    showMatches(
                        listOf(
                            "CRC bate com o cheats.xml" to exact,
                            "Mesmo código, CRC diferente (pode não funcionar)" to sameCode,
                            "Por nome (ID diferente; endereços podem não bater)" to byName
                        )
                    )
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Erro ao ler o cheats.xml: ${e.message}" }
            }
        }
    }

    private fun showMatches(sections: List<Pair<String, List<GameNode>>>) {
        matches = sections.flatMap { it.second }
        selected.clear()
        list.removeAllViews()
        status.text = "ROM: $romName | código $romCode | CRC $romCrc"
        if (matches.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Nada encontrado com esse código, CRC ou nome. Tente outro termo na busca."
            })
            return
        }
        for ((title, games) in sections) {
            if (games.isEmpty()) continue
            list.addView(TextView(this).apply {
                text = "\n== $title =="
                textSize = 14f
            })
            for (g in games) {
                list.addView(TextView(this).apply {
                    text = "${g.name}  [${g.gameId}]"
                    textSize = 16f
                })
                addItems(g.items, 0)
            }
        }
    }

    private fun addItems(items: List<Item>, depth: Int) {
        for (item in items) {
            when (item) {
                is CheatItem -> list.addView(CheckBox(this).apply {
                    text = item.name + (item.note?.let { "\n$it" } ?: "")
                    setPadding(depth * 48 + 16, 8, 16, 8)
                    setOnCheckedChangeListener { _, on ->
                        if (on) selected.add(item) else selected.remove(item)
                    }
                })
                is FolderItem -> {
                    list.addView(TextView(this).apply {
                        text = "▸ ${item.name}"
                        setPadding(depth * 48 + 16, 16, 16, 4)
                    })
                    addItems(item.items, depth + 1)
                }
            }
        }
    }

    private fun collect(items: List<Item>, out: MutableSet<Item>) {
        for (item in items) {
            when (item) {
                is CheatItem -> out.add(item)
                is FolderItem -> collect(item.items, out)
            }
        }
    }

    /**
     * Exporta os cheats marcados (ou todos, se all = true) num único jogo
     * com o ID da ROM escolhida, para o melonDS aceitar.
     */
    private fun export(all: Boolean) {
        val rCrc = romCrc
        val rCode = romCode
        if (rCrc == null || rCode == null) {
            status.text = "Escolha a ROM primeiro."
            return
        }
        val sel: Set<Item> = if (all) {
            Collections.newSetFromMap(IdentityHashMap<Item, Boolean>()).also { s ->
                matches.forEach { collect(it.items, s) }
            }
        } else {
            selected
        }
        if (sel.isEmpty()) {
            status.text = "Nenhum cheat para exportar."
            return
        }
        val kept = matches.flatMap { CheatDb.prune(it.items, sel) }
        // O melonDS só lê cheats dentro de <folder>: os soltos vão para uma pasta "Sem pasta".
        val loose = kept.filterIsInstance<CheatItem>()
        val folders = kept.filterNot { it is CheatItem }
        val items: MutableList<Item> = (
            if (loose.isEmpty()) folders else listOf<Item>(FolderItem("Sem pasta", null, loose.toMutableList())) + folders
        ).toMutableList()
        val game = GameNode(romName.substringBeforeLast('.'), "$rCode $rCrc", null, items)
        val xml = CheatDb.write(listOf(game))
        val fileName = "${sanitize(game.name)}-$rCrc.xml"
        val app = applicationContext
        io.execute {
            try {
                val path = Exporter.saveToDownloads(app, fileName, xml)
                runOnUiThread {
                    status.text = "Salvo em:\n$path\n\nNo melonDS: Import Cheats e escolha esse arquivo."
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Erro ao salvar: ${e.message}" }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c: Cursor ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment ?: "rom"
    }

    private fun sanitize(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
