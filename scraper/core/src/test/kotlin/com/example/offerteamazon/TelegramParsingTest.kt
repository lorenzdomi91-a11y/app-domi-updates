package com.example.offerteamazon

import com.example.offerteamazon.data.remote.TelegramDataSource
import com.example.offerteamazon.feed.FeedGap
import com.example.offerteamazon.feed.OfferFeed
import com.example.offerteamazon.feed.OfferFeedCodec
import com.example.offerteamazon.model.Categories
import com.example.offerteamazon.model.Categorizer
import com.example.offerteamazon.model.Offer
import com.example.offerteamazon.model.OfferDedup
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Post Telegram di esempio -> offerta letta correttamente (nessuna rete). */
class TelegramParsingTest {

    private val dataSource = TelegramDataSource()
    private val processMessage = TelegramDataSource::class.java
        .getDeclaredMethod("processMessage", Element::class.java, String::class.java)
        .apply { isAccessible = true }

    private fun parse(html: String): Offer {
        val element = Jsoup.parse(
            """<div class="tgme_widget_message" data-post="chan/1"><div class="tgme_widget_message_text">$html</div>
            <time datetime="2026-11-07T05:00:00+00:00"></time></div>"""
        ).selectFirst(".tgme_widget_message")!!
        val offer = processMessage.invoke(dataSource, element, "testchan") as Offer?
        assertNotNull("post non riconosciuto", offer)
        return offer!!
    }

    @Test
    fun priceAboveOneThousandWithOriginalAndCoupon() {
        val o = parse("""🔥 <b>MINIMO STORICO</b><br><b>Samsung Galaxy S24 Ultra 512GB</b><br>a soli <b>1.199,00€</b> invece di <s>1.499,00€</s><br>Codice sconto: SAVE20<br><a href="https://www.amazon.it/dp/B0CMDRCZBJ?tag=x">link</a>""")
        assertEquals("1.199,00 €", o.discountedPrice)
        assertEquals("1.499,00 €", o.originalPrice)
        assertEquals(20, o.discountPercentage)
        assertEquals("Samsung Galaxy S24 Ultra 512GB", o.title)
        assertEquals("SAVE20", o.couponCode)
        assertEquals(Categories.SMARTPHONE, o.category)
    }

    @Test
    fun motorolaIsNotAutoAndArrowMeansFinalPrice() {
        val o = parse("""Motorola Edge 50 Pro<br>Prezzo 349€ ➡️ ora 299€<br><a href="https://www.amazon.it/dp/B0D1234567">link</a>""")
        assertEquals(Categories.SMARTPHONE, o.category)
        assertEquals("299,00 €", o.discountedPrice)
        assertEquals("349,00 €", o.originalPrice)
    }

    @Test
    fun priceErrorInBodyAndPercentFallback() {
        val o = parse("""ERRORE DI PREZZO 🚨<br>TV LG OLED 65" a 1.049€<br>-45%<br><a href="https://www.amazon.it/dp/B0C1111111">link</a>""")
        assertEquals(Categories.PRICE_ERROR, o.category)
        assertEquals(45, o.discountPercentage)
        assertEquals("1.049,00 €", o.discountedPrice)
    }

    @Test
    fun variantsDoNotCreateFakeDiscount() {
        val o = parse("""iPhone 15 128GB 899€ / 256GB 999€<br><a href="https://www.amazon.it/dp/B0C2222222">link</a>""")
        assertNull(o.originalPrice)
        assertEquals("899,00 €", o.discountedPrice)
    }

    @Test
    fun discountAmountIsNotThePrice() {
        val o = parse("""Friggitrice ad aria Cosori<br>Coupon da spuntare in pagina<br>Sconto di 20€, paghi 79,99€<br><a href="https://www.amazon.it/dp/B0C3333333">link</a>""")
        assertEquals("Applica in pagina", o.couponCode)
        assertEquals("79,99 €", o.discountedPrice)
        assertEquals(Categories.HOME, o.category)
    }

    @Test
    fun feedRoundTripAndDedup() {
        val a = parse("""Cuffie Sony WH-1000XM5<br>a 249€ invece di 399€<br><a href="https://www.amazon.it/dp/B0B1111111">link</a>""")
        val b = a.copy(id = "altro", timestamp = a.timestamp + 1000, discountedPrice = "239,00 €")
        val feed = OfferFeed(generatedAt = 123L, channels = listOf("testchan"), offers = OfferDedup.deduplicate(listOf(a, b)))
        assertEquals(1, feed.offers.size)
        val decoded = OfferFeedCodec.decode(OfferFeedCodec.encode(feed))!!
        assertEquals(123L, decoded.generatedAt)
        assertEquals("239,00 €", decoded.offers.single().discountedPrice)
        assertEquals(a.title, decoded.offers.single().title)
    }

    // --- Casi reali trovati nel feed del 17/11/2026 ---

    @Test
    fun roundupPostUsesOnlyFirstProduct() {
        val o = parse(
            """💻 Migliori offerte tech di oggi<br><br>1) 👉🏻 Blink videocamera esterna 2K+ con proiettore<br>💶 45,99€ invece di 114,97€<br>➡ <a href="https://www.amazon.it/dp/B0D1111AAA">ACQUISTA QUI</a><br><br>""" +
                """2) 👉🏻 Dreame Matrix10 Pro robot aspirapolvere 30.000 Pa<br>💶 569,00€ invece di 999,00€<br>➡ <a href="https://www.amazon.it/dp/B0D2222BBB">ACQUISTA QUI</a><br><br>""" +
                """3) 👉🏻 Beats Studio Buds+ auricolari true wireless<br>💶 89,00€ invece di 174,05€<br>➡ <a href="https://www.amazon.it/dp/B0D3333CCC">ACQUISTA QUI</a>"""
        )
        assertEquals("Blink videocamera esterna 2K+ con proiettore", o.title)
        assertEquals("45,99 €", o.discountedPrice)
        assertEquals("114,97 €", o.originalPrice)
        assertEquals(60, o.discountPercentage)
        assertEquals("B0D1111AAA", o.id)
    }

    @Test
    fun gosuManiaHeaderIsNotTheTitle() {
        val o = parse(
            """<b>OFFERTA + CODICE</b><br><br>🛍Tineco Floor One i5 Stretch Aspirapolvere Lavatrice, 20.000Pa, Piatto a 180°<br>💰Prezzo iniziale: 169,00 €<br>💰Prezzo finale: 140,99 €<br>👾Codice Sconto: DOTINECO<br>🔗<a href="https://www.amazon.it/dp/B0D4444DDD">Link Prodotto</a>🔗"""
        )
        assertEquals("Tineco Floor One i5 Stretch Aspirapolvere Lavatrice, 20.000Pa, Piatto a 180°", o.title)
        assertEquals("140,99 €", o.discountedPrice)
        assertEquals("169,00 €", o.originalPrice)
        assertEquals("DOTINECO", o.couponCode)
        assertEquals(Categories.HOME, o.category)
    }

    @Test
    fun newCategories() {
        fun cat(title: String) = parse("""$title<br>a 9,99€<br><a href="https://www.amazon.it/dp/B0D5555EEE">link</a>""").category
        assertEquals(Categories.FOOD, cat("by Amazon - Cibo per Gatti - 3Kg."))
        assertEquals(Categories.FOOD, cat("Gimoka Espresso Intenso 70 capsule compatibili A Modo Mio"))
        assertEquals(Categories.FOOD, cat("Lagavulin 16 Anni Scotch Single Malt Whisky con Astuccio"))
        assertEquals(Categories.PC, cat("CHERRY XTRFY M68 Wireless, Mouse Gaming Senza Fili"))
        assertEquals(Categories.FASHION, cat("Skechers Uno Golden Air Sneaker da Donna"))
        assertEquals(Categories.BEAUTY, cat("Tangle Teezer - Spazzola per Capelli"))
        assertEquals(Categories.BEAUTY, cat("Magnesio e Potassio 60 capsule integratore"))
        assertEquals(Categories.HOME, cat("De'Longhi macchina caffè con capsule"))
    }

    @Test
    fun productNameWinsOverAccessoryWords() {
        fun cat(title: String) = Categorizer.categorize(title, title)
        assertEquals(Categories.BEAUTY, cat("Gillette Lamette Mach 3, 20 Cartucce per Rasoio Barba Uomo"))
        assertEquals(Categories.PC, cat("TP-Link RE190 Ripetitore Wi-Fi AC750Mbps, Dual-Band"))
        assertEquals(Categories.HOME, cat("Dash Pods Detersivo Lavatrice In Capsule, 150 Lavaggi"))
        assertEquals(Categories.HOME, cat("Fairy Platinum Pastiglie Lavastoviglie Tutto in Uno, 170 Caps"))
        assertEquals(Categories.FASHION, cat("Zaino bagaglio a mano con scomparto imbottito per laptop"))
        assertEquals(Categories.PC, cat("GIGABYTE GO27Q32 Monitor Gaming OLED 27 2K QHD"))
        assertEquals(Categories.PC, cat("MSI GeForce RTX 5070 Ti 16G Gaming Trio OC Scheda Grafica"))
        assertEquals(Categories.KIDS, cat("LEGO Technic BMW M4 GT3 EVO Auto da corsa 42226"))
        assertEquals(Categories.KIDS, cat("Huggies Little Movers Pannolini 102 Pezzi"))
        assertEquals(Categories.HOME, cat("FILINK Deumidificatore 16 L al giorno"))
        assertEquals(Categories.GENERIC, cat("Death Magnetic"))
        assertEquals(Categories.KIDS, Categories.canonical(Categories.KIDS))
    }

    @Test
    fun linkAmazonIsAnAmazonLink() {
        // Offerte Ogni Ora: senza rete il link non si risolve, ma il post non va scartato
        val o = parse("""Lampada da tavolo LED<br>a 12,99€<br><a href="https://link.amazon/B0j4BtyMt">link</a>""")
        assertEquals("12,99 €", o.discountedPrice)
        val copy = o.copy(id = "altro_post", timestamp = o.timestamp + 1)
        assertEquals(1, OfferDedup.deduplicate(listOf(o, copy)).size)
        // stessa offerta da un altro canale, con il prodotto riconosciuto: resta quella
        val known = o.copy(id = "B0C9999997", amazonUrl = "https://www.amazon.it/dp/B0C9999997")
        assertEquals(listOf(known), OfferDedup.deduplicate(listOf(o, known)))
        // stesso titolo ma prezzo diverso: sono due offerte
        assertEquals(2, OfferDedup.deduplicate(listOf(o, known.copy(discountedPrice = "15,99 €"))).size)
    }

    @Test
    fun fullFeedOnlyWhenThePhoneIsBehind() {
        val o = parse("""Lampada<br>a 9,99€<br><a href="https://www.amazon.it/dp/B0C9999998">link</a>""")
        val feed = OfferFeed(5_000, listOf("a"), listOf(o.copy(timestamp = 1_000), o.copy(id = "x", timestamp = 4_000)))
        assertEquals(true, FeedGap.needsFullFeed(null, feed))
        assertEquals(true, FeedGap.needsFullFeed(500, feed))
        assertEquals(false, FeedGap.needsFullFeed(2_000, feed))
        assertEquals(false, FeedGap.needsFullFeed(null, feed.copy(offers = emptyList())))
    }

    @Test
    fun sameShortLinkIsOneOffer() {
        // link corto non risolto (senza rete): conta il link stesso
        val a = parse("""Prodotto misterioso<br>a 19,99€<br><a href="https://www.amazon.it/dp/B0C9999999">link</a>""")
            .copy(id = "post_1", amazonUrl = "https://amzn.to/46fPopi")
        val b = a.copy(id = "altro_post", timestamp = a.timestamp + 1)
        val c = a.copy(id = "terzo_post", amazonUrl = "https://amzlink.to/az0hws6GGsyXh")
        assertEquals(2, OfferDedup.deduplicate(listOf(a, b, c)).size)
        assertEquals(1, OfferDedup.deduplicate(listOf(a, b)).size)
    }

    @Test
    fun channelAvatarIsNeverTheProductImage() {
        val element = Jsoup.parse(
            """<div class="tgme_widget_message" data-post="chan/2">
            <a class="tgme_widget_message_user_photo"><img src="https://cdn4.telesco.pe/file/avatar.jpg"></a>
            <div class="tgme_widget_message_text">Cuffie Sony WH-1000XM5<br>a 249€ invece di 399€<br><a href="https://www.amazon.it/dp/B0B1111111">link</a></div>
            <time datetime="2026-11-17T05:00:00+00:00"></time></div>"""
        ).selectFirst(".tgme_widget_message")!!
        val o = processMessage.invoke(dataSource, element, "testchan") as Offer
        assertEquals("", o.imageUrl)
        // Nessuna foto nel post: resta la foto Amazon dall'ASIN
        assertEquals(listOf("https://m.media-amazon.com/images/P/B0B1111111.01._SCLZZZZZZZ_SX500_.jpg"),
            com.example.offerteamazon.model.ProductImages.candidates(o))
    }
    // --- Rete VereOfferte (ScontiFans, Bombe&Offerte, Hardware&Offerte): link amzlink.to ---

    @Test
    fun scontiFansPostWithAmzlink() {
        val o = parse("""<b>‼️ Minimo Storico</b>&nbsp;<br/><br/> <b>Neutro Roberts, Bagnoschiuma Nutriente 600 ml</b><br/><br/>✅ <a href="https://www.amazon.it/dp/B0VERE0001">https://amzlink.to/az0hws6GGsyXh</a><br/>💰<b> 9,01€</b> invece di 16,48€ (-45%)<br/><br/>🚚 <b>Venduto e spedito da <i>Amazon</i></b><br/><br/>▶️ <a href="https://t.me/ScontiFans">@ScontiFans</a>""")
        assertEquals("Neutro Roberts, Bagnoschiuma Nutriente 600 ml", o.title)
        assertEquals("9,01 €", o.discountedPrice)
        assertEquals("16,48 €", o.originalPrice)
        assertEquals(45, o.discountPercentage)
        assertEquals(Categories.BEAUTY, o.category)
    }

    @Test
    fun bombeOfferteHeadlineIsNotTheTitle() {
        val o = parse("""💣 <b>Bombetta ddr4</b> 💣<br/><br/>⚡️<b>Corsair Vengeance LPX 16GB (2 X 8GB), DDR4 3200MHz, CL16</b><br/><br/>✅👉 <a href="https://www.amazon.it/dp/B0VERE0002">https://amzlink.to/az0AyyxkgSPYe</a><br/><br/>💰 <b>68,58€</b><br/>🚚 Venduto e spedito da <i>Amazon</i>""")
        assertEquals("Corsair Vengeance LPX 16GB (2 X 8GB), DDR4 3200MHz, CL16", o.title)
        assertEquals("68,58 €", o.discountedPrice)
        assertEquals(Categories.PC, o.category)
    }

    @Test
    fun percentInProductNameIsNotADiscount() {
        val o = parse("""📌 <b>Redragon K617 Fizz 60% Wired RGB Layout ITALIANO</b><br/><br/>✅ <a href="https://www.amazon.it/dp/B0VERE0003">https://amzlink.to/az0zhVH4OVApc</a><br/><br/>💰 <b>36,99€</b>""")
        assertEquals("36,99 €", o.discountedPrice)
        assertNull(o.discountPercentage)
    }

    @Test
    fun bulletRoundupUsesFirstProduct() {
        val o = parse("""<b>💣 BOMBE AMAZON BLACK FRIDAY<br/></b><br/>➤ <a href="https://www.amazon.it/dp/B0VERE0004">Portatile HP OMEN 16" – Ryzen 8940HX, 144Hz, RTX 5070, 16GB/512GB</a><br/>💰 <b>1279€</b><br/><br/>🖥️ <b>MONITOR</b><br/>➤ <a href="https://www.amazon.it/dp/B0VERE0005"><b>AOC Q27G4ZDRAD 27" QHD 240Hz QD-OLED</b></a><br/>💣 <b>319€</b><br/><br/>➤ <a href="https://www.amazon.it/dp/B0VERE0006"><b>AOC Q27G42XE 27" QHD Fast IPS 180Hz</b></a><br/>💣 <b>119€</b>""")
        assertEquals("Portatile HP OMEN 16\" – Ryzen 8940HX, 144Hz, RTX 5070, 16GB/512GB", o.title)
        assertEquals("1.279,00 €", o.discountedPrice)
        assertEquals(Categories.PC, o.category)
    }
    // --- Prodigeek / Prezzone / JustTrackIt: "Prezzo: 149.89€" ---

    @Test
    fun prezzoneMultiBuyPercentIsNotADiscount() {
        val o = parse("""<b>Mellin 3, Latte di Crescita Liquido - 6x1L (6L) | Dal 1° Anno Compiuto al 2° Anno, Pronto all&#39;uso FORMATO CONVENIENZA</b><br/><br/>👉 <a href="https://www.amazon.it/dp/B0PREZ0001">link</a><br/><br/>💰 <b>Prezzo: 8.28€ + Spedizione Gratuita Prime</b><br/>✅ <b>Risparmia il 5% acquistando 4 articoli</b><br/><b>🇮🇹 Venduto e spedito da Amazon</b>""")
        assertEquals("Mellin 3, Latte di Crescita Liquido - 6x1L (6L)", o.title)
        assertEquals("8,28 €", o.discountedPrice)
        assertNull(o.discountPercentage)
    }

    @Test
    fun materialPercentInProductLineIsNotADiscount() {
        val o = parse("""<b>Under Armour BRACanish - Reggiseno Sportivo da Donna | elastico, 88% poliestere, 12% elastan</b><br/><br/>👉 <a href="https://www.amazon.it/dp/B0PREZ0002">link</a><br/><br/>💰 <b>Prezzo: 17.5€ + Spedizione Gratuita Prime</b>""")
        assertEquals("17,50 €", o.discountedPrice)
        assertNull(o.discountPercentage)
    }

    @Test
    fun justTrackItFlashBuyLinkIsNotTheTitle() {
        val o = parse("""<b>PlayStation 5 Standard Console + God of War Ragnarök</b><br/><br/>♻️ <b>Usato</b><br/>👉 <a href="https://www.amazon.it/dp/B0JUST0001">link</a><br/><br/><a href="https://web.justtrack.it/jbi.php?d=x">⚡️Acquisto lampo</a><br/><br/>💰 <b>Prezzo: 682.41€ + Spedizione Gratuita Prime</b><br/><b>🇮🇹 Venduto e spedito da Amazon Seconda Mano</b>""")
        assertEquals("PlayStation 5 Standard Console + God of War Ragnarök", o.title)
        assertEquals("682,41 €", o.discountedPrice)
        assertEquals(Categories.USED, o.category)
    }
}
