package com.example.offerteamazon.model

import java.text.Normalizer

/**
 * Assegna la categoria a un'offerta.
 *
 * Ogni categoria ha parole "forti" (dicono che cos'è il prodotto: "lamette", "tiragraffi"),
 * "normali" e "deboli" (marche o indizi generici). Vince la parola più forte; a parità, quella che
 * compare prima nel titolo, perché in italiano il nome del prodotto sta quasi sempre all'inizio
 * ("Zaino per laptop" è uno zaino, "Lamette, 20 cartucce" non sono cartucce per stampante).
 *
 * Le parole sono intere e senza accenti; l'asterisco finale accetta ogni desinenza ("scarp*").
 */
object Categorizer {

    private class Rule(val category: String, val weight: Int, val regex: Regex)

    private const val STRONG = 3
    private const val NORMAL = 2
    private const val WEAK = 1

    private val PRICE_ERROR = words(
        "errore prezzo", "errore di prezzo", "errori di prezzo", "prezzo errato", "prezzo sbagliato",
        "bug prezzo", "prezzo bug", "price error",
    )
    private val USED = words("warehouse", "seconda mano", "usato garantito", "ricondizionat*")

    private val RULES: List<Rule> = buildList {
        fun cat(category: String, strong: String, normal: String = "", weak: String = "") {
            for ((weight, text) in listOf(STRONG to strong, NORMAL to normal, WEAK to weak)) {
                val terms = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (terms.isNotEmpty()) add(Rule(category, weight, words(*terms.toTypedArray())))
            }
        }

        cat(
            Categories.AUDIO,
            strong = """cuffie, cuffia, auricolar*, airpods, soundbar, earbuds, galaxy buds, headset, headphones, nearphones, subwoofer,
                cassa bluetooth, casse bluetooth, speaker, altoparlant*, echo dot, echo pop, echo studio, giradischi, amplificatore""",
            normal = "jbl, marshall, bose, sennheiser, sonos, radio portatile, radiosveglia",
        )
        cat(
            Categories.SMARTWATCH,
            strong = """smartwatch*, smart watch, apple watch, galaxy watch, smart band, fitness tracker, amazfit, fitbit, garmin,
                anello intelligente, smart ring, oura ring, ringconn, occhiali smart, smart glasses, ai glasses, meta glasses, ray-ban meta""",
        )
        cat(
            Categories.TV,
            strong = """smart tv, televisor*, proiettor*, videoproiettor*, fire tv, chromecast, decoder, staffa tv, supporto tv""",
            normal = "tv, qled, oled",
        )
        cat(
            Categories.SMARTPHONE,
            strong = """smartphone, cellulare, telefono, tablet, powerbank, power bank, caricatore, caricatori, caricabatteri*, smarttag*, airtag*,
                vetro temperato, pellicola, magsafe, cavo usb*, cavo lightning, cavetto, cavo per iphone, penna per apple, stazione di ricarica""",
            normal = """iphone, ipad, galaxy s*, galaxy a*, galaxy z*, redmi, realme, google pixel, pixel, oppo, honor, motorola,
                micro sd, microsd*, cover, usb type-c, pendrive""",
            weak = "xiaomi, iniu, tocol",
        )
        cat(
            Categories.PC,
            strong = """laptop, notebook, macbook, chromebook, vivobook, mini pc, pc fisso, monitor, scheda madre, scheda video, scheda grafica, schede video,
                geforce, radeon rx, tastiera, mouse, ssd, hard disk, stampante, stampanti, toner, webcam, microfono, router, modem, access point,
                ripetitore wifi, ripetitore wi-fi, wifi mesh, saponetta wifi, scheda di rete, powerline, switch di rete, switch ethernet, hub usb, docking, dissipatore,
                raffreddatore cpu, case atx, case microatx, case mesh, case pc, mid-tower, processore, memoria ram, chiavetta usb, displayport,
                alloggiamento per computer, supporto per pc, cartucc* hp, cartucc* canon, cartucc* epson, cartuccia di inchiostro, cartucce di inchiostro, pasta termica""",
            normal = """alimentatore modulare, alimentatore pc, alimentatore atx, alimentazione atx, ventole, rtx, gtx, ryzen, intel core, nas, ddr4, ddr5, nvme,
                atx, aio, hdmi, cavo ethernet, windows 11, nasync, thermalright, multipack inchiostr*""",
            weak = "corsair, logitech, tp-link, mercusys, gigabyte, asus rog, cartucce, modem*",
        )
        cat(
            Categories.GAMING,
            strong = """playstation, ps5, ps4, xbox, nintendo, joystick, dualsense, joypad, gamepad, sedia gaming, controller, volante gaming, videogioc*, videogame*""",
            normal = "switch 2, switch, steam deck, call of duty, legend of zelda, super mario",
        )
        cat(
            Categories.KIDS,
            strong = """lego, funko, pannolin*, pampers, huggies, sacco nanna, sacchi nanna, passeggin*, seggiolino auto, seggiolone, biberon, tettarell*, ciuccio, ciucci,
                bambola, bambole, barbie, giocattol*, peluche, puzzle, gioco da tavolo, giochi da tavolo, gioco di carte, gioco arcade, gioco di societa,
                costruzioni magnetiche, tessere magnetiche, magnetic tiles, hot wheels, playmobil, pokemon, yu-gi-oh, carte collezionabili,
                set dentizione, massaggiagengive, vaschetta bagnetto, bagnetto, cancelletto di sicurezza, baby monitor, latte di crescita, latte per neonati,
                aptamil, mellin, plasmon, omogeneizzat*, baby wipes, salviette neonat*, tiralatte, fasciatoio, walkie talkie bambini, macchina telecomandata,
                auto telecomandat*, monster truck, pista per biglie, trenino, action figure, personaggio, figura da collezione, my mini pet, collectible, uno no mercy, uno flip, uno gigante,
                pistola ad acqua, starter set, gioco per bambini, trucchi da viso per travestimenti, costume carnevale, macchinina, slime, drone, droni, fisher-price, macchina fotografica bambini""",
            normal = """chicco, clementoni, ravensburger, hasbro, mattel, tommee tippee, nuby, hipp, neonato, neonati, gioco,
                giochi, giocator*, zuru, radio flyer, masters of the universe, jurassic world, trudi, zapf, bandai""",
            weak = "bambini, bambino, bambina, disney, bimbo, bimbi",
        )
        cat(
            Categories.FOOD,
            strong = """crocchette, lettiera, cibo per, cibo umido, cibo secco, umido per, per gatti, per gatto, gattin*, per cani, per cane, tappetini assorbenti, cuccia, guinzaglio, pettorina,
                tiragraffi, trasportino, snack, barrette, biscott*, cioccolat*, capsule caffe, caffe capsule, capsule compatibili, cialde, cialda, caffe in grani, caffe macinato,
                caffe borbone, tonno, pasta, mezze penne, spaghetti, penne rigate, fusilli, olio extra, olio di oliva, whisky, rum, dry gin, vodka, vino, prosecco,
                spumante, champagne, blanc de blancs, birra, liquore, amaro, lattine, acqua minerale, tisan*, infus*, te sfuso, english breakfast, chewing gum, caramell*, cereali,
                merendine, wafer, confettura, marmellata, salsa di soia, passata, pelati, nutella, crema spalmabile, patatine, chips, croccantini, energy drink, red bull,
                monster energy, fagioli, legumi, rooibos, bevanda, preparato per bevanda, cacao, zucchero, farina, riso, calza della befana, panettone, pandoro, torrone""",
            normal = """nescafe, dolce gusto, l'or, lavazza, kimbo, gimoka, ferrero, kinder, lindt, haribo, loacker, barilla, la molisana, twinings, nesquik, alpro, kitkat,
                m&m's, high protein, protein bar, nakd, cane, cani, gatto, gatti, acquario, mangime""",
            weak = "capsule, caffe, bio",
        )
        cat(
            Categories.HOME,
            strong = """aspirapolvere, friggitric*, air fryer, airfryer, robot da cucina, macchina caffe, macchina da caffe, macchina per caffe, macchinetta caffe, tritacaffe, macinacaffe,
                detersivo, detergente, pastiglie lavastoviglie, curalavastoviglie, dash pods, pentol*, padell*, wok, casseruol*, tegam*, bistecchier*, materass*, cuscin*,
                piumone, copripiumin*, lenzuol*, coperta, scaldasonno, asciugaman*, accappatoio, tappeto, tenda, lampad*, lampadin*, plafonier*, striscia led, strisce led, faretto,
                torcia, scopa, spazzolone, lavapavimenti, forno, microonde, lavatric*, lavastoviglie, asciugatric*, frigorifer*, congelator*, frullator*, tritatutto,
                impastatrice, tostapane, bollitore, estrattor*, spremiagrumi, gelatiera, macchina sottovuoto, sacchetti sottovuoto, ammorbident*, profumatore bucato, smacchiat*, sgrassator*,
                disgorgant*, igienizzant*, wc net, panni, carta igienica, carta assorbente, asciugatutto, rotolo di carta, sacchetti, sacchi immondizia, sacchi pattumiera, pattumier*,
                bicchier*, piatti, posate, tazz*, borracc*, thermos, contenitor*, barattol*, porta pranzo, sac a poche, girafrittata, stendibiancheria, ferro da stiro,
                levapelucchi, portabiancheria, sacchi biancheria, mollette, appendiabiti, scarpiera, mensol*, scaffal*, armadi*, cassettier*, scrivania, sedia, divano,
                sedile wc, porta rotolo, set da bagno, soffione, rubinetto, carrello, ventilator*, stufa, stufetta, termoventilator*, termosifone, deumidificator*,
                umidificator*, purificatore, condizionatore, climatizzatore, telecamer*, videocamer*, videocitofon*, ring intercom, citofono, presa smart, prese smart, ciabatta multipresa, multipresa,
                interruttor*, dimmer, termostato, candel*, diffusore di aromi, albero di natale, luci di natale, addobb*, insettic*, anti tarme, antitarme, bilancia da cucina,
                termometro per carne, robot tagliaerba, zerbino, orologio da parete, cavo elettrico, pile ministilo, pile stilo, pile, batterie a moneta, batterie ricaricabili""",
            normal = """cucina, delonghi, de'longhi, nespresso, fairy, finish, vileda, swiffer, spontex, dyson, dreame, roborock, ecovacs, lefant, bialetti, lagostina, moulinex, ariete,
                philips hue, energizer, duracell, varta, yankee candle, vanish, dixan, lenor, chanteclair, grohe, caraffa, vassoio, bowl, ciotola, arredo, kartell""",
            weak = "casa, bagno, amazon basics, led, cecotec, taurus, imetec",
        )
        cat(
            Categories.BEAUTY,
            strong = """spazzolin*, testine di ricambio, testina di ricambio, oral-b, rasoi*, lamett*, oneblade, piastra capelli, piastra per capelli, asciugacapelli, phon, arricciacapelli,
                spazzola asciugacapelli, spazzola modellante, spazzola ad aria, spazzola per capelli, eau de parfum, eau de toilette, profumo, cofanetto profumo, crema viso, crema mani, crema corpo, crema ricca, crema riparatrice,
                crema solare, cc cream, bb cream, shampoo, balsamo, maschera viso, maschera capelli, bagnoschiuma, bagnodoccia, gel doccia, doccia crema, sapone, saponetta, epilator*, depilator*, regolabarba, tagliacapelli,
                deodorant*, desodor*, dentifric*, collutori*, filo interdentale, contorno occhi, siero, make up, mascara, rossett*, lipstick, lip oil, lucidalabbra, matita labbra, smalto, fondotinta, blush,
                struccant*, coloration, tinta capelli, colorazione capelli, skincare, melatonina, integrator*, magnesio, vitamin*, multivitamin*, omega 3, collagene, proteine, creatina, compresse,
                capsule vegane, capsule vegetali, gummies, fermenti lattici, probiotic*, berberina, cardo mariano, assorbent*, preservativ*, misuratore pressione, saturimetro, termometro,
                cerotti, bilancia pesapersone, bilancia impedenziometrica, pistola massaggio, massaggiatore, palla da ginnastica, tappetino yoga, tapis roulant, cyclette, manubri, lozione, elastici per capelli,
                gel detergente, salviette struccanti, antirughe, antiforfora, slip assorbenti""",
            normal = """braun, gillette, nivea, clinique, avene, rilastil, revlon, garnier, rimmel, kiko, l'oreal, maybelline, erbolario, bottega verde, collistar, mugler, dove, neutro roberts,
                capelli, barba, denti, pelle secca, trucco, fragranza, paradenti, enterogermina""",
            weak = "viso",
        )
        cat(
            Categories.DIY,
            strong = """trapan*, avvitator*, smerigliatric*, motosega, soffiator*, chiave inglese, chiavi inglesi, cacciavit*, martello, set di mole, set di 3 mole, dremel, dashcam, compressore, pistola di soffiaggio,
                giardinaggio, tagliaerba, decespugliator*, idropulitric*, tergicristall*, tergilunotto, autoradio, trasmettitore fm, antigelo, liquido radiator*, olio motore, lightbar, faro led,
                cassetta degli attrezzi, cassetta di plastica per gli attrezzi, cassetta attrezzi, serratura, rullo per pittura, pennello, vernice, silicone sigillante, nastro adesivo, tasselli, viti, clavos,
                paracolpi, concime, terriccio, irrigazione, cavi batteria, avviatore, booster avviamento, portachiavi inclusi, caricabatterie auto, caricatore auto, caricabatteria da auto, saldatrice""",
            normal = "per auto, per moto, fai da te, dewalt, makita, bosch professional, einhell, attrezzi, utensil*, casco, black+decker",
            weak = "auto, moto, bosch, garage",
        )
        cat(
            Categories.FASHION,
            strong = """scarp*, sneaker*, stival*, pantofol*, ciabatt*, sandal*, moccasin*, mocassin*, magliett*, maglia, maglie, maglione, t-shirt, polo, canott*, pantalon*, giacc*, giubb*, piumino, felpa, felpe, sweatshirt, hoodie, pullover,
                tuta, jeans, leggings, camici*, vestito, gonna, intimo, boxer, slip, reggisen*, bra, calzin*, calze, collant, pigiam*, bikini, costume da bagno, cappell*, berrett*, beanie, sciarpa, guanti, cintura, marsupio, hip pack, polsino,
                zain*, backpack, trolley, valigi*, borsa, borse, borsone, teambag, tracolla, portafoglio, portafogli, orologio da polso, orologio da donna, orologio da uomo, orologio uomo, orologio donna, anello, collana, bracciale, orecchini,
                occhiali da sole, sunglasses, shoes, satchel, tee, wristband""",
            normal = """nike, adidas, puma, geox, skechers, columbia, the north face, under armour, tommy hilfiger, calvin klein, levi's, asics, reebok, new balance, vans, converse, timberland, napapijri, guess, eastpak, kipling,
                swarovski, michael kors, emporio armani, marco tozzi, salewa, jack & jones, naturino, sorel, oakley, nomination, joma, venum, clarks""",
            weak = "uomo, donna, unisex, taglia",
        )
    }

    /** Categoria del prodotto dal titolo; se il titolo non basta, dal testo del post. */
    fun categorize(title: String, postText: String): String {
        val body = normalize(postText).substringBefore("t.me/")
        // "Errore di prezzo" e "usato" sono scritti nel corpo del post, quasi mai nel titolo.
        if (PRICE_ERROR.containsMatchIn(body)) return Categories.PRICE_ERROR
        if (USED.containsMatchIn(body)) return Categories.USED

        return best(normalize(title), minWeight = WEAK)
            // Nel testo del post contano solo le parole chiare: il resto è spesso pubblicità del canale.
            ?: best(body.substringBefore("seguici"), minWeight = NORMAL)
            ?: Categories.GENERIC
    }

    private fun best(text: String, minWeight: Int): String? {
        if (text.isBlank()) return null
        var found: Rule? = null
        var position = Int.MAX_VALUE
        for (rule in RULES) {
            if (rule.weight < minWeight || rule.weight < (found?.weight ?: 0)) continue
            val start = rule.regex.find(text)?.range?.first ?: continue
            if (rule.weight > (found?.weight ?: 0) || start < position) {
                found = rule
                position = start
            }
        }
        return found?.category
    }

    /** Minuscolo, senza accenti e con spazi singoli ("Caffè" -> "caffe"). */
    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace('’', '\'')
            .replace(SPACES, " ")
            .trim()

    private val MARKS by lazy { Regex("\\p{Mn}+") }
    private val SPACES by lazy { Regex("\\s+") }

    private fun words(vararg terms: String): Regex {
        val body = terms.joinToString("|") { term ->
            term.trim().split(Regex("\\s+")).joinToString(" ") { w ->
                if (w.endsWith("*")) Regex.escape(w.dropLast(1)) + "[\\p{L}\\d]*" else Regex.escape(w)
            }
        }
        return Regex("(?<![\\p{L}\\d])(?:$body)(?![\\p{L}\\d])")
    }
}
