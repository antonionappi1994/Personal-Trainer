package app.lampo.training

/** Una domanda a scelta multipla; [correct] è l'indice della risposta giusta. */
class Question(val text: String, val options: List<String>, val correct: Int)

class SampleText(val id: String, val title: String, val body: String, val questions: List<Question>) {
    val wordCount: Int get() = body.split(Regex("\\s+")).count { it.isNotBlank() }
}

/** Racconti originali per i test di lettura (scritti per Lampo, liberi da diritti). */
object SampleTexts {
    fun forLanguage(lang: String): List<SampleText> = if (lang == "it") italian else english

    private val italian = listOf(
        SampleText(
            "lighthouse", "La custode del faro",
            """
            Marta faceva la custode del faro di Capo Sereno da undici anni. Ogni sera saliva i novantadue gradini della torre, puliva le lenti con un panno di lino e accendeva la grande lampada che girava fino all'alba.
            Una notte di novembre il vento cominciò a soffiare così forte da far tremare le finestre. Verso mezzanotte Marta vide una piccola luce verde ondeggiare tra le onde: era il Gabbiano, il peschereccio dei fratelli Russo, che cercava di rientrare in porto.
            Proprio in quel momento la lampada del faro si spense. Il motore che la faceva girare si era bloccato e non c'era tempo per ripararlo. Marta afferrò la vecchia lanterna a petrolio del nonno, la accese e uscì sul ballatoio. Per più di un'ora la fece oscillare a destra e a sinistra, con le mani gelate, finché la luce verde non superò gli scogli ed entrò nel porto.
            La mattina dopo i tre fratelli salirono al faro, ancora bagnati, per ringraziarla. Marta disse soltanto che aveva fatto il suo lavoro.
            In primavera, però, trovò davanti alla porta un regalo: un piccolo albero di limoni in un vaso di terracotta, con un biglietto che diceva "Per la luce che non si è spenta". Marta lo mise vicino alla finestra della cucina, dove il sole arriva per primo, e ogni anno, a maggio, i suoi fiori profumano tutta la torre.
            """.trimIndent(),
            listOf(
                Question("Come si chiamava il peschereccio?", listOf("Albatros", "Gabbiano", "Sirena", "Delfino"), 1),
                Question("Che cosa smise di funzionare durante la tempesta?", listOf("La radio", "La porta della torre", "La lampada del faro", "La campana"), 2),
                Question("Quale regalo ricevette Marta in primavera?", listOf("Un albero di limoni", "Un cane", "Un dipinto del faro", "Una barca"), 0),
            ),
        ),
        SampleText(
            "notebook", "Il quaderno blu",
            """
            Leo aveva preso in prestito dalla biblioteca un libro sulla storia dei treni, ma quando lo aprì a casa ne scivolò fuori un quaderno dalla copertina blu, consumata agli angoli. Dentro non c'erano appunti di scuola: c'erano ricette, scritte a mano con una calligrafia minuta e ordinata. Pane, focacce, biscotti, e accanto a ogni ricetta una data e una piccola nota, come "piaciuto a tutti" oppure "meno sale la prossima volta".
            Sull'ultima pagina c'era un nome, Anna Ferri, e l'indirizzo di un panificio in via dei Mulini. Il giorno dopo Leo ci andò in bicicletta. Dietro il bancone c'era una signora con i capelli bianchi raccolti in una crocchia. Quando vide il quaderno si portò le mani al viso: lo aveva perso tre anni prima, durante un trasloco, e lo credeva ormai sparito per sempre.
            Per ringraziarlo, Anna gli propose di tornare il sabato mattina, all'alba, per imparare a fare il pane. Leo accettò. Scoprì che il segreto del suo pane più famoso non era la farina né il forno, ma un pizzico di cardamomo, aggiunto all'impasto quando nessuno guardava.
            Oggi Leo ha diciannove anni e il sabato lavora ancora al panificio. Il quaderno blu è sempre lì, sopra la mensola, e ogni tanto anche lui ci aggiunge una ricetta.
            """.trimIndent(),
            listOf(
                Question("Dove trovò Leo il quaderno?", listOf("Su una panchina", "Dentro un libro della biblioteca", "In un treno", "Nel cestino della bicicletta"), 1),
                Question("Che cosa conteneva il quaderno?", listOf("Disegni di treni", "Lettere d'amore", "Ricette", "Appunti di scuola"), 2),
                Question("Qual era il segreto del pane di Anna?", listOf("Un pizzico di cardamomo", "Il miele", "Un forno a legna", "Il lievito madre"), 0),
            ),
        ),
        SampleText(
            "station", "La stazione in quota",
            """
            Ivo lavorava da solo in una stazione meteorologica a duemilaquattrocento metri, raggiungibile soltanto a piedi o, d'inverno, con l'elicottero. Il suo compito era semplice e preciso: ogni tre ore leggeva temperatura, pressione e velocità del vento, e trasmetteva i dati alla valle. La misura che preferiva era quella delle tre di notte, quando il silenzio era così totale da sembrare un suono.
            Una notte d'ottobre, mentre usciva con la torcia, vide due occhi brillare vicino al pluviometro. Era una volpe, magra e curiosa, che lo osservava senza paura. Tornò la notte seguente, e quella dopo ancora. Ivo la chiamò Bussola, perché arrivava sempre dalla stessa direzione, da nord.
            Durante l'inverno Bussola sparì per qualche settimana. Ivo pensò che non l'avrebbe più rivista. Poi, a febbraio, la notte più fredda dell'anno, con il termometro a diciannove gradi sotto zero, la volpe ricomparve. Non era sola: dietro di lei camminavano due cuccioli, con il pelo ancora arruffato.
            Ivo annotò la temperatura sul registro, come sempre. Poi, in un angolo della pagina, aggiunse a matita una riga che nessuno in valle avrebbe mai letto: "Bussola più due".
            """.trimIndent(),
            listOf(
                Question("A che ora era la misura preferita da Ivo?", listOf("A mezzanotte", "Alle tre di notte", "All'alba", "A mezzogiorno"), 1),
                Question("Perché Ivo chiamò la volpe Bussola?", listOf("Perché era rossa come un ago", "Perché arrivava sempre da nord", "Perché lo guidò a casa", "Perché trovò una bussola"), 1),
                Question("Quanti gradi segnava il termometro nella notte più fredda?", listOf("Meno nove", "Meno diciannove", "Meno ventinove", "Zero"), 1),
            ),
        ),
    )

    private val english = listOf(
        SampleText(
            "lighthouse", "The Lighthouse Keeper",
            """
            Marta had been the keeper of the Cape Serene lighthouse for eleven years. Every evening she climbed the ninety-two steps of the tower, cleaned the lenses with a linen cloth and switched on the great lamp that turned until dawn.
            One November night the wind began to blow so hard that the windows rattled. Around midnight Marta saw a small green light rocking among the waves: it was the Seagull, the fishing boat of the Russo brothers, trying to get back to the harbour.
            At that very moment the lighthouse lamp went dark. The motor that turned it had jammed, and there was no time to fix it. Marta grabbed her grandfather's old oil lantern, lit it and stepped out onto the gallery. For more than an hour she swung it left and right, her hands frozen, until the green light slipped past the rocks and into the harbour.
            The next morning the three brothers climbed up to the lighthouse, still soaked, to thank her. Marta only said that she had done her job.
            In spring, though, she found a gift outside her door: a small lemon tree in a terracotta pot, with a note that read "For the light that did not go out". Marta put it by the kitchen window, where the sun arrives first, and every May its blossoms fill the whole tower with their scent.
            """.trimIndent(),
            listOf(
                Question("What was the fishing boat called?", listOf("Albatross", "Seagull", "Mermaid", "Dolphin"), 1),
                Question("What stopped working during the storm?", listOf("The radio", "The tower door", "The lighthouse lamp", "The bell"), 2),
                Question("What gift did Marta receive in spring?", listOf("A lemon tree", "A dog", "A painting of the lighthouse", "A boat"), 0),
            ),
        ),
        SampleText(
            "notebook", "The Blue Notebook",
            """
            Leo had borrowed a book about the history of trains from the library, but when he opened it at home a notebook slipped out, its blue cover worn at the corners. Inside there were no school notes: there were recipes, handwritten in small, tidy letters. Bread, flatbreads, biscuits, and next to every recipe a date and a short note, like "everyone loved it" or "less salt next time".
            On the last page there was a name, Anna Ferri, and the address of a bakery on Mill Street. The next day Leo cycled there. Behind the counter stood a woman with white hair tied in a bun. When she saw the notebook she raised her hands to her face: she had lost it three years earlier, while moving house, and believed it was gone forever.
            To thank him, Anna invited him to come back on Saturday morning, at dawn, to learn how to make bread. Leo accepted. He discovered that the secret of her most famous loaf was neither the flour nor the oven, but a pinch of cardamom, added to the dough when nobody was looking.
            Today Leo is nineteen and still works at the bakery on Saturdays. The blue notebook is always there, on the shelf, and every now and then he adds a recipe of his own.
            """.trimIndent(),
            listOf(
                Question("Where did Leo find the notebook?", listOf("On a bench", "Inside a library book", "On a train", "In his bicycle basket"), 1),
                Question("What was inside the notebook?", listOf("Drawings of trains", "Love letters", "Recipes", "School notes"), 2),
                Question("What was the secret of Anna's bread?", listOf("A pinch of cardamom", "Honey", "A wood-fired oven", "Sourdough starter"), 0),
            ),
        ),
        SampleText(
            "station", "The High Station",
            """
            Ivo worked alone at a weather station two thousand four hundred metres up, reachable only on foot or, in winter, by helicopter. His task was simple and precise: every three hours he read the temperature, the pressure and the wind speed, and sent the data down to the valley. His favourite reading was the one at three in the morning, when the silence was so complete it almost sounded like something.
            One October night, as he went out with his torch, he saw two eyes shining near the rain gauge. It was a fox, thin and curious, watching him without fear. It came back the following night, and the one after that. Ivo named it Compass, because it always arrived from the same direction, from the north.
            During the winter Compass disappeared for a few weeks. Ivo thought he would never see it again. Then, in February, on the coldest night of the year, with the thermometer at nineteen degrees below zero, the fox came back. It was not alone: behind it walked two cubs, their fur still ruffled.
            Ivo wrote the temperature in the logbook, as always. Then, in a corner of the page, he added in pencil a line that nobody in the valley would ever read: "Compass plus two".
            """.trimIndent(),
            listOf(
                Question("At what time was Ivo's favourite reading?", listOf("At midnight", "At three in the morning", "At dawn", "At noon"), 1),
                Question("Why did Ivo name the fox Compass?", listOf("Because it was red like a needle", "Because it always came from the north", "Because it guided him home", "Because he found a compass"), 1),
                Question("What did the thermometer show on the coldest night?", listOf("Minus nine", "Minus nineteen", "Minus twenty-nine", "Zero"), 1),
            ),
        ),
    )
}
