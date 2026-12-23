package com.example.offerteamazon.scraper

import com.example.offerteamazon.data.remote.TelegramDataSource
import com.example.offerteamazon.feed.OfferFeed
import com.example.offerteamazon.feed.OfferFeedCodec
import com.example.offerteamazon.model.Categories
import com.example.offerteamazon.model.Categorizer
import com.example.offerteamazon.model.DefaultChannels
import com.example.offerteamazon.model.Offer
import com.example.offerteamazon.model.OfferDedup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import kotlin.system.exitProcess

/**
 * Scraper centrale: legge i canali Telegram una volta per tutti e scrive offerte.json.
 * Gira su GitHub Actions (repository app-domi-updates) ogni 15 minuti.
 *
 * Uso: scraper <offerte.json> [canali.txt] [offerte-72h.json]
 *  - offerte.json: file da aggiornare (se esiste, le offerte recenti vengono mantenute)
 *  - canali.txt:   un canale per riga, # per i commenti (facoltativo)
 *  - offerte-72h.json: tutte le offerte delle ultime 72 ore (facoltativo). L'app scarica di solito
 *    solo offerte.json, più leggero, e questo quando è rimasta indietro.
 */
private const val KEEP_HOURS = 72L
private const val MAX_OFFERS = 500
private const val MAX_ARCHIVE = 4000 // sicurezza: in 72 ore ne arrivano circa 2000

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        System.err.println("Uso: scraper <offerte.json> [canali.txt] [offerte-72h.json]")
        exitProcess(2)
    }
    val output = File(args[0])
    val channelsFile = args.getOrNull(1)?.let(::File)

    val archive = args.getOrNull(2)?.let(::File)

    val channels = channelsFile?.takeIf { it.isFile }?.readLines()
        ?.map { it.substringBefore('#').trim().removePrefix("@") }
        ?.filter { it.isNotEmpty() }
        ?.takeIf { it.isNotEmpty() }
        ?: DefaultChannels.initial
    val activeChannels = channels.filterNot { DefaultChannels.isBlacklisted(it) }.distinctBy { it.lowercase() }

    // L'archivio contiene già le offerte del feed breve; al primo giro si parte da quest'ultimo.
    val previous = readFeed(archive) ?: readFeed(output)
    val dataSource = TelegramDataSource()

    val results: List<Pair<String, List<Offer>>> = runBlocking {
        val slots = Semaphore(4)
        activeChannels.map { channel ->
            async(Dispatchers.IO) {
                slots.withPermit {
                    val offers = try {
                        dataSource.fetchTelegramOffers(channel)
                    } catch (e: Exception) {
                        println("ERRORE $channel: ${e.message}")
                        emptyList()
                    }
                    println("Canale $channel: ${offers.size} offerte")
                    channel to offers
                }
            }
        }.awaitAll()
    }

    val fresh = results.flatMap { it.second }
    val okChannels = results.filter { it.second.isNotEmpty() }.map { it.first }
    println("Totale: ${fresh.size} offerte da ${okChannels.size}/${activeChannels.size} canali")

    val now = System.currentTimeMillis()
    if (fresh.isEmpty() && previous != null) {
        // Telegram non ha risposto: il feed resta com'era (con la sua data), così l'app
        // si accorge che è vecchio e legge i canali da sola.
        println("Nessuna offerta nuova: feed invariato")
        return
    }

    val threshold = now - KEEP_HOURS * 60 * 60 * 1000
    val merged = OfferDedup.deduplicate(previous?.offers.orEmpty().map(::refreshCategory) + fresh)
        .filter { it.timestamp >= threshold }
        .sortedByDescending { it.timestamp }
        .take(MAX_ARCHIVE)

    fun feedOf(offers: List<Offer>) = OfferFeed(
        generatedAt = now,
        // I canali che l'app non deve più leggere da sola: tutti quelli gestiti qui.
        channels = activeChannels,
        offers = offers,
    )
    writeFeed(output, feedOf(merged.take(MAX_OFFERS)))
    archive?.let { writeFeed(it, feedOf(merged)) }
    val generic = merged.count { Categories.canonical(it.category) == Categories.GENERIC }
    println("Senza categoria: $generic/${merged.size}")
}

private fun readFeed(file: File?): OfferFeed? =
    file?.takeIf { it.isFile }?.readText()?.let { OfferFeedCodec.decode(it) }

private fun writeFeed(file: File, feed: OfferFeed) {
    file.parentFile?.mkdirs()
    file.writeText(OfferFeedCodec.encode(feed))
    println("Scritto ${file.path}: ${feed.offers.size} offerte")
}

/** Le offerte già nel feed prendono la categoria delle regole attuali (dopo una modifica alle regole). */
private fun refreshCategory(offer: Offer): Offer = when (Categories.canonical(offer.category)) {
    // stabilite dal testo completo del post, che nel feed può essere accorciato
    Categories.PRICE_ERROR, Categories.USED -> offer
    else -> offer.copy(category = Categorizer.categorize(offer.title, offer.description))
}
