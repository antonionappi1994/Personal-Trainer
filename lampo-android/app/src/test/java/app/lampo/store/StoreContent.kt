package app.lampo.store

import app.lampo.LampoApplication
import app.lampo.data.Book
import app.lampo.data.BookFormat
import app.lampo.data.DayStat
import app.lampo.data.Stats
import app.lampo.data.TestResult
import app.lampo.parser.ParsedBook
import app.lampo.parser.ParsedChapter
import app.lampo.reader.Tokenizer
import java.time.LocalDate

/** Libreria e statistiche dimostrative (opere di pubblico dominio) per screenshot e video. */
object StoreContent {
    class Sample(val id: String, val title: String, val author: String, val format: BookFormat, val chapters: List<ParsedChapter>, val progress: Float)

    private val it = listOf(
        Sample(
            "promessi", "I promessi sposi", "Alessandro Manzoni", BookFormat.EPUB,
            listOf(
                ParsedChapter("Capitolo I", listOf(
                    "Quel ramo del lago di Como, che volge a mezzogiorno, tra due catene non interrotte di monti, tutto a seni e a golfi, a seconda dello sporgere e del rientrare di quelli, vien, quasi a un tratto, a ristringersi, e a prender corso e figura di fiume, tra un promontorio a destra, e un'ampia costiera dall'altra parte.",
                    "Il ponte, che ivi congiunge le due rive, par che renda ancor più sensibile all'occhio questa trasformazione, e segni il punto in cui il lago cessa, e l'Adda rincomincia, per ripigliar poi nome di lago dove le rive, allontanandosi di nuovo, lascian l'acqua distendersi e rallentarsi in nuovi golfi e in nuovi seni.",
                    "La costiera, formata dal deposito di tre grossi torrenti, scende appoggiata a due monti contigui, l'uno detto di san Martino, l'altro, con voce lombarda, il Resegone, dai molti suoi cocuzzoli in fila, che in vero lo fanno somigliare a una sega.",
                )),
                ParsedChapter("Capitolo II", listOf(
                    "Si racconta che il principe di Condé dormì profondamente la notte avanti la giornata di Rocroi: ma, in primo luogo, era molto affaticato; secondariamente aveva già date tutte le disposizioni necessarie, e stabilito ciò che dovesse fare, la mattina.",
                )),
            ), 0.34f,
        ),
        Sample("pinocchio", "Le avventure di Pinocchio", "Carlo Collodi", BookFormat.PDF, listOf(ParsedChapter("I", listOf("C'era una volta... Un re! diranno subito i miei piccoli lettori. No, ragazzi, avete sbagliato. C'era una volta un pezzo di legno."))), 0.72f),
        Sample("zeno", "La coscienza di Zeno", "Italo Svevo", BookFormat.MOBI, listOf(ParsedChapter("Prefazione", listOf("Io sono il dottore di cui in questa novella si parla talvolta con parole poco lusinghiere."))), 0.12f),
        Sample("mattia", "Il fu Mattia Pascal", "Luigi Pirandello", BookFormat.EPUB, listOf(ParsedChapter("I", listOf("Una delle poche cose, anzi forse la sola ch'io sapessi di certo era questa: che mi chiamavo Mattia Pascal."))), 1f),
        Sample("articolo", "Perché leggiamo più veloce di quanto pensiamo", "lampo.app", BookFormat.WEB, listOf(ParsedChapter("", listOf("Gli occhi passano gran parte del tempo a saltare da una parola all'altra."))), 0.5f),
    )

    private val en = listOf(
        Sample(
            "pride", "Pride and Prejudice", "Jane Austen", BookFormat.EPUB,
            listOf(
                ParsedChapter("Chapter 1", listOf(
                    "It is a truth universally acknowledged, that a single man in possession of a good fortune, must be in want of a wife.",
                    "However little known the feelings or views of such a man may be on his first entering a neighbourhood, this truth is so well fixed in the minds of the surrounding families, that he is considered the rightful property of some one or other of their daughters.",
                    "\"My dear Mr. Bennet,\" said his lady to him one day, \"have you heard that Netherfield Park is let at last?\" Mr. Bennet replied that he had not.",
                    "\"But it is,\" returned she; \"for Mrs. Long has just been here, and she told me all about it.\" Mr. Bennet made no answer.",
                )),
                ParsedChapter("Chapter 2", listOf(
                    "Mr. Bennet was among the earliest of those who waited on Mr. Bingley. He had always intended to visit him, though to the last always assuring his wife that he should not go.",
                )),
            ), 0.34f,
        ),
        Sample("moby", "Moby-Dick", "Herman Melville", BookFormat.PDF, listOf(ParsedChapter("Loomings", listOf("Call me Ishmael. Some years ago, never mind how long precisely, having little or no money in my purse, I thought I would sail about a little."))), 0.72f),
        Sample("frank", "Frankenstein", "Mary Shelley", BookFormat.MOBI, listOf(ParsedChapter("Letter 1", listOf("You will rejoice to hear that no disaster has accompanied the commencement of an enterprise which you have regarded with such evil forebodings."))), 0.12f),
        Sample("alice", "Alice's Adventures in Wonderland", "Lewis Carroll", BookFormat.EPUB, listOf(ParsedChapter("Down the Rabbit-Hole", listOf("Alice was beginning to get very tired of sitting by her sister on the bank, and of having nothing to do."))), 1f),
        Sample("article", "Why we read faster than we think", "lampo.app", BookFormat.WEB, listOf(ParsedChapter("", listOf("Our eyes spend most of their time jumping from one word to the next."))), 0.5f),
    )

    fun samples(lang: String) = if (lang == "it") it else en

    /** Riempie la libreria; restituisce l'id del libro principale. */
    fun seed(app: LampoApplication, lang: String): String {
        val now = System.currentTimeMillis()
        val list = samples(lang)
        list.forEachIndexed { i, s ->
            val file = app.books.textFile(s.id)
            file.parentFile?.mkdirs()
            // I libri brevi vengono ripetuti per avere durate realistiche.
            val chapters = if (i == 0) {
                val label = if (lang == "it") "Capitolo" else "Chapter"
                val paragraphs = s.chapters.flatMap { it.paragraphs }
                List(24) { k -> ParsedChapter("$label ${k + 1}", List(10) { paragraphs }.flatten()) }
            } else List(40) { s.chapters[0] }
            Tokenizer.writeCache(ParsedBook(s.title, s.author, chapters), file)
            val words = Tokenizer.readCache(file).size
            app.books.upsert(
                Book(
                    id = s.id, title = s.title, author = s.author, format = s.format, wordCount = words,
                    position = ((words - 1) * s.progress).toInt(),
                    addedAt = now - (i + 1) * 86_400_000L,
                    lastOpenedAt = now - i * 3_600_000L,
                    finishedAt = if (s.progress >= 1f) now - 86_400_000L else null,
                )
            )
        }
        val main = list[0]
        val words = Tokenizer.readCache(app.books.textFile(main.id)).words
        val target = if (lang == "it") "promontorio" else "universally"
        app.books.updatePosition(main.id, words.indices.firstOrNull { it > words.size / 3 && words[it].startsWith(target) } ?: 0)

        val today = LocalDate.now().toEpochDay()
        val minutes = listOf(12, 18, 9, 22, 15, 26, 17, 11, 20, 24, 16, 19, 23, 21, 14, 25, 18, 27, 22, 19, 24, 28, 20, 23, 26, 21, 25, 29, 24, 16)
        val wpm = (0 until 30).map { 280 + it * 6 + (it % 3) * 9 }
        val days = (0 until 30).associate { k ->
            val day = today - (29 - k)
            day to DayStat(day, minutes[k] * wpm[k], minutes[k] * 60_000L)
        }
        val tests = listOf(
            TestResult(today - 20, now - 20 * 86_400_000L, "t1", 300, 3, 3),
            TestResult(today - 12, now - 12 * 86_400_000L, "t2", 350, 3, 3),
            TestResult(today - 5, now - 5 * 86_400_000L, "t3", 420, 2, 3),
            TestResult(today - 1, now - 86_400_000L, "t4", 400, 3, 3),
        )
        app.stats.replaceAll(Stats(days, tests, booksFinished = 3))
        return main.id
    }
}
