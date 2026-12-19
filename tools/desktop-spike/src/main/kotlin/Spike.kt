import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.RIL_WORD
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.walk

/**
 * Plan step 1: checks the parts of the desktop version that could fail.
 *   pdf <file|folder>     PDFium: open, text with boxes, page pictures, timings
 *   ocr <file> <page>     draws the page and reads it with Tesseract (deu+eng)
 *   embed gpu|cpu         EmbeddingGemma: load, embed, cosine check
 *   answer gpu|cpu        Gemma 4 E2B: load (with vision), text answer, picture text
 */
val pdfiumLib: Path = Path(System.getenv("PDFIUM_LIB") ?: System.getProperty("os.name").let {
    when {
        it.startsWith("Windows") -> "native/pdfium/bin/pdfium.dll"
        it.startsWith("Mac") -> "native/pdfium/lib/libpdfium.dylib"
        else -> "native/pdfium/lib/libpdfium.so"
    }
})
val modelDir: Path = Path(System.getProperty("user.home"), ".local/share/Cramdex/models")
val tessdata: String = System.getenv("TESSDATA") ?: "native/tessdata"

fun ms(start: Long) = (System.nanoTime() - start) / 1_000_000

fun main(args: Array<String>) {
    println("OS ${System.getProperty("os.name")} ${System.getProperty("os.arch")}, Java ${System.getProperty("java.version")}")
    when (args.firstOrNull()) {
        "pdf" -> pdf(Path(args[1]))
        "ocr" -> ocr(Path(args[1]), args[2].toInt() - 1)
        "embed" -> embed(args[1] == "gpu")
        "answer" -> answer(args[1] == "gpu", args.getOrNull(2)?.let(::Path))
        else -> println("use: pdf <file|folder> | ocr <file> <page> | embed gpu|cpu | answer gpu|cpu [pdf]")
    }
}

fun pdf(target: Path) {
    val t0 = System.nanoTime()
    val pdfium = PdfiumFfm(pdfiumLib)
    println("PDFium loaded in ${ms(t0)} ms")
    val files = if (target.isDirectory()) target.walk().filter { it.toString().endsWith(".pdf") }.sorted().toList() else listOf(target)
    var pages = 0; var chars = 0; var lowText = 0; var rotated = 0; var failed = 0
    val t = System.nanoTime()
    for (f in files) {
        try {
            pdfium.Document(f).use { d ->
                for (i in 0 until d.pageCount) {
                    val p = d.text(i)
                    pages++; chars += p.chars.size
                    if (p.text.count { it.isLetter() } < 25) lowText++
                    if (p.rotation != 0) rotated++
                }
            }
        } catch (e: Exception) { failed++; println("FAILED ${f.fileName}: ${e.message}") }
    }
    println("${files.size} PDFs, $pages pages, $chars characters, $lowText pages with < 25 letters, $rotated turned pages, $failed failed; text of all pages in ${ms(t)} ms")

    val first = files.first()
    pdfium.Document(first).use { d ->
        val p = d.text(0)
        println("First page of ${first.fileName}: ${p.width} x ${p.height} pt, rotation ${p.rotation}")
        println("  text: " + p.text.replace(Regex("\\s+"), " ").take(160))
        p.chars.firstOrNull { it.ch > 32 }?.let { println("  first box: '${Character.toString(it.ch)}' l=${"%.1f".format(it.left)} t=${"%.1f".format(it.top)} r=${"%.1f".format(it.right)} b=${"%.1f".format(it.bottom)}") }
        val tr = System.nanoTime()
        val img = d.render(0, 1600)
        println("  page picture 1600 px wide in ${ms(tr)} ms")
        File("out").mkdirs()
        ImageIO.write(img, "png", File("out/page1.png"))
        println("  saved out/page1.png")
    }
}

fun ocr(file: Path, page: Int) {
    val img = PdfiumFfm(pdfiumLib).Document(file).use { it.render(page, 2000) }
    val t0 = System.nanoTime()
    val api = TessBaseAPI()
    check(api.Init(tessdata, "deu+eng") == 0) { "Tesseract cannot load $tessdata" }
    println("Tesseract ${org.bytedeco.tesseract.global.tesseract.TessVersion().string} loaded in ${ms(t0)} ms")
    val rgb = ByteArray(img.width * img.height * 3)
    var k = 0
    for (y in 0 until img.height) for (x in 0 until img.width) {
        val c = img.getRGB(x, y)
        rgb[k++] = (c shr 16).toByte(); rgb[k++] = (c shr 8).toByte(); rgb[k++] = c.toByte()
    }
    val t = System.nanoTime()
    api.SetImage(rgb, img.width, img.height, 3, img.width * 3)
    check(api.Recognize(null) == 0) { "recognition failed" }
    val it = api.GetIterator()
    val words = mutableListOf<String>()
    var firstBox = ""
    if (it != null) {
        val x1 = IntPointer(1L); val y1 = IntPointer(1L); val x2 = IntPointer(1L); val y2 = IntPointer(1L)
        do {
            val w = it.GetUTF8Text(RIL_WORD) ?: continue
            words += w.string
            if (firstBox.isEmpty() && it.BoundingBox(RIL_WORD, x1, y1, x2, y2)) {
                firstBox = "'${w.string}' at ${x1.get()},${y1.get()}-${x2.get()},${y2.get()} px, confidence ${"%.0f".format(it.Confidence(RIL_WORD))}"
            }
            w.deallocate()
        } while (it.Next(RIL_WORD))
    }
    println("OCR of page ${page + 1}: ${words.size} words in ${ms(t)} ms, mean confidence ${api.MeanTextConf()}")
    println("  first word: $firstBox")
    println("  text: " + words.joinToString(" ").take(300))
    api.End()
}

fun embed(gpu: Boolean) {
    val cache = File("out/cache").apply { mkdirs() }
    val t0 = System.nanoTime()
    val e = EmbeddingEngine(EmbeddingEngineConfig(
        modelPath = modelDir.resolve("embeddinggemma-2-text-270m.litertlm").toString(),
        backend = if (gpu) Backend.GPU() else Backend.CPU(),
        cacheDir = cache.absolutePath,
        maxInputLength = 1024,
    ))
    e.initialize()
    println("EmbeddingGemma on the ${if (gpu) "GPU" else "CPU"}: loaded in ${ms(t0)} ms")
    val opts = EmbeddingOptions(normalize = true)
    fun vec(s: String) = e.computeEmbedding(listOf<InputData>(InputData.Text(s)), opts).embedding
    val q = vec("task: search result | query: What is OFDM?")
    val docs = listOf(
        "OFDM splits a wide channel into many narrow orthogonal subcarriers, each carrying a low symbol rate.",
        "Orthogonal frequency division multiplexing uses an IFFT at the sender and a cyclic prefix against echoes.",
        "The adaptive LMS filter changes its weights step by step to make the error signal small.",
    ).map { "title: none | text: $it" }
    val passage = "title: none | text: " + "Signal processing with OFDM subcarriers and the cyclic prefix. ".repeat(25)
    vec(passage) // warm up
    val t = System.nanoTime()
    repeat(10) { vec(passage) }
    println("  one ~200-word passage: ${ms(t) / 10} ms")
    val tb = System.nanoTime()
    val batch = e.computeEmbeddingBatch(List(8) { listOf<InputData>(InputData.Text(passage)) }, opts)
    println("  batch of 8: ${ms(tb)} ms (${batch.size} vectors of ${batch.first().embedding.size})")
    docs.forEach { d ->
        val v = vec(d)
        val cos = q.indices.sumOf { (q[it] * v[it]).toDouble() }
        println("  cosine ${"%.3f".format(cos)}  ${d.drop(20).take(60)}")
    }
    e.close()
}

fun answer(gpu: Boolean, pdf: Path?) {
    val cache = File("out/cache").apply { mkdirs() }
    val t0 = System.nanoTime()
    val engine = Engine(EngineConfig(
        modelDir.resolve("gemma-4-E2B-it.litertlm").toString(),
        if (gpu) Backend.GPU() else Backend.CPU(), if (gpu) Backend.GPU() else Backend.CPU(), null,
        4096, 1, cache.absolutePath,
    ))
    engine.initialize()
    println("Gemma 4 E2B on the ${if (gpu) "GPU" else "CPU"} (with vision): loaded in ${ms(t0)} ms")
    val cfg = ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 0), maxOutputToken = 200)

    engine.createConversation(cfg).use { c ->
        val t = System.nanoTime()
        val r = c.sendMessage(Message.user("In two sentences: what is the cyclic prefix in OFDM for?")).toString()
        println("  text answer in ${ms(t)} ms: ${r.replace('\n', ' ').take(300)}")
    }
    if (pdf != null) {
        val img: BufferedImage = PdfiumFfm(pdfiumLib).Document(pdf).use { it.render(1, 896) }
        val png = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
        engine.createConversation(cfg).use { c ->
            val t = System.nanoTime()
            val r = c.sendMessage(Message.user(Contents.of(Content.ImageBytes(png), Content.Text("Describe the content of this slide in 3 sentences.")))).toString()
            println("  picture text (page 2 of ${pdf.fileName}) in ${ms(t)} ms: ${r.replace('\n', ' ').take(400)}")
        }
    }
    engine.close()
}
