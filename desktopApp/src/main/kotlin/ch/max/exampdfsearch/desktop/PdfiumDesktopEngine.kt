package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import ch.max.exampdfsearch.pdf.PageRotation
import ch.max.exampdfsearch.pdf.PageText
import ch.max.exampdfsearch.pdf.PdfDocument
import ch.max.exampdfsearch.pdf.PdfEngine
import ch.max.exampdfsearch.pdf.PdfPasswordException
import ch.max.exampdfsearch.pdf.TextBox
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.io.IOException
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_CHAR
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import java.nio.file.Path

/**
 * PDFium (the pdfium-binaries build, the same engine as on the tablet) called through Java's Foreign Function API.
 * PDFium is not thread safe, so every call goes through one lock for all documents.
 */
class PdfiumDesktopEngine(library: Path) : PdfEngine {
    private val linker = Linker.nativeLinker()
    private val lookup = SymbolLookup.libraryLookup(library, Arena.global())

    /** C `unsigned long`: 32 bits on Windows, 64 bits on Linux and macOS. */
    private val windows = System.getProperty("os.name").startsWith("Windows")
    private val ulong = if (windows) JAVA_INT else JAVA_LONG

    private fun fn(name: String, ret: MemoryLayout?, vararg args: MemoryLayout): MethodHandle {
        val sym = lookup.find(name).orElseThrow { IllegalStateException("PDFium has no $name") }
        return linker.downcallHandle(sym, if (ret == null) FunctionDescriptor.ofVoid(*args) else FunctionDescriptor.of(ret, *args))
    }

    private val initLibrary = fn("FPDF_InitLibrary", null)
    private val loadDocument = fn("FPDF_LoadDocument", ADDRESS, ADDRESS, ADDRESS)
    private val getLastError = fn("FPDF_GetLastError", ulong)
    private val closeDocument = fn("FPDF_CloseDocument", null, ADDRESS)
    private val getPageCount = fn("FPDF_GetPageCount", JAVA_INT, ADDRESS)
    private val loadPage = fn("FPDF_LoadPage", ADDRESS, ADDRESS, JAVA_INT)
    private val closePage = fn("FPDF_ClosePage", null, ADDRESS)
    private val pageWidth = fn("FPDF_GetPageWidthF", JAVA_FLOAT, ADDRESS)
    private val pageHeight = fn("FPDF_GetPageHeightF", JAVA_FLOAT, ADDRESS)
    private val sizeByIndex = fn("FPDF_GetPageSizeByIndexF", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS)
    private val pageRotation = fn("FPDFPage_GetRotation", JAVA_INT, ADDRESS)
    private val textLoad = fn("FPDFText_LoadPage", ADDRESS, ADDRESS)
    private val textClose = fn("FPDFText_ClosePage", null, ADDRESS)
    private val textCount = fn("FPDFText_CountChars", JAVA_INT, ADDRESS)
    private val textGet = fn("FPDFText_GetText", JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS)
    private val textCharBox = fn("FPDFText_GetCharBox", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    private val bitmapCreateEx = fn("FPDFBitmap_CreateEx", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT)
    private val bitmapFill = fn("FPDFBitmap_FillRect", JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ulong)
    private val bitmapDestroy = fn("FPDFBitmap_Destroy", null, ADDRESS)
    private val renderPage = fn("FPDF_RenderPageBitmap", null, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT)

    init { synchronized(LOCK) { initLibrary.invoke() } }

    override fun open(file: File): PdfDocument = synchronized(LOCK) {
        val doc = Arena.ofConfined().use { a ->
            loadDocument.invoke(a.allocateFrom(file.absolutePath), MemorySegment.NULL) as MemorySegment
        }
        if (doc == MemorySegment.NULL) {
            val code = (getLastError.invoke() as Number).toLong()
            if (code == FPDF_ERR_PASSWORD) throw PdfPasswordException()
            throw IOException("PDFium cannot open ${file.name} (error $code)")
        }
        try {
            val count = getPageCount.invoke(doc) as Int
            val aspects = Arena.ofConfined().use { a ->
                val size = a.allocate(8)
                FloatArray(count) { i ->
                    sizeByIndex.invoke(doc, i, size)
                    size.get(JAVA_FLOAT, 4) / size.get(JAVA_FLOAT, 0)
                }
            }
            Document(doc, aspects)
        } catch (e: Throwable) {
            closeDocument.invoke(doc)
            throw e
        }
    }

    private inner class Document(private val doc: MemorySegment, private val aspects: FloatArray) : PdfDocument {
        @Volatile private var closed = false
        override val pageCount: Int get() = aspects.size
        override fun aspect(index: Int): Float = aspects[index]

        private inline fun <T> page(index: Int, block: (MemorySegment) -> T): T {
            check(!closed) { "document closed" }
            val p = loadPage.invoke(doc, index) as MemorySegment
            if (p == MemorySegment.NULL) error("Page ${index + 1} cannot be opened")
            try { return block(p) } finally { closePage.invoke(p) }
        }

        override fun render(index: Int, widthPx: Int, heightPx: Int): ImageBitmap {
            // PDFium draws straight into memory that Skia then copies: BGRA, which is Skia's N32 on these platforms.
            val stride = widthPx * 4
            val pixels = ByteArray(stride * heightPx)
            Arena.ofConfined().use { a ->
                val buf = a.allocate(pixels.size.toLong())
                synchronized(LOCK) {
                    page(index) { p ->
                        val bmp = bitmapCreateEx.invoke(widthPx, heightPx, FPDFBitmap_BGRA, buf, stride) as MemorySegment
                        try {
                            bitmapFill.invoke(bmp, 0, 0, widthPx, heightPx, if (windows) 0xFFFFFFFF.toInt() else 0xFFFFFFFFL)
                            renderPage.invoke(bmp, p, 0, 0, widthPx, heightPx, 0, FPDF_ANNOT or FPDF_LCD_TEXT_OFF)
                        } finally { bitmapDestroy.invoke(bmp) }
                    }
                }
                MemorySegment.copy(buf, JAVA_BYTE, 0, pixels, 0, pixels.size)
            }
            val info = ImageInfo(widthPx, heightPx, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
            return Image.makeRaster(info, pixels, stride).toComposeImageBitmap()
        }

        override fun pageText(index: Int): PageText? = synchronized(LOCK) {
            page(index) { p ->
                // Width and height of the page as it is shown (after /Rotate), like the Android wrapper gives them.
                val w = pageWidth.invoke(p) as Float
                val h = pageHeight.invoke(p) as Float
                val rotation = pageRotation.invoke(p) as Int
                val tp = textLoad.invoke(p) as MemorySegment
                if (tp == MemorySegment.NULL) return@page PageText("", emptyList())
                try {
                    val n = textCount.invoke(tp) as Int
                    Arena.ofConfined().use { a ->
                        val text = if (n > 0) {
                            // UTF-16 units plus the closing zero; one unit per character index, as the boxes are.
                            val out = a.allocate(JAVA_CHAR, (n + 1).toLong())
                            val written = textGet.invoke(tp, 0, n, out) as Int
                            CharArray((written - 1).coerceIn(0, n)) { out.getAtIndex(JAVA_CHAR, it.toLong()) }.concatToString()
                        } else ""
                        val l = a.allocate(JAVA_DOUBLE); val r = a.allocate(JAVA_DOUBLE)
                        val b = a.allocate(JAVA_DOUBLE); val t = a.allocate(JAVA_DOUBLE)
                        val boxes = ArrayList<TextBox>(n)
                        for (i in 0 until n) {
                            textCharBox.invoke(tp, i, l, r, b, t)
                            val s = PageRotation.toShown(
                                l.get(JAVA_DOUBLE, 0).toFloat(), t.get(JAVA_DOUBLE, 0).toFloat(),
                                r.get(JAVA_DOUBLE, 0).toFloat(), b.get(JAVA_DOUBLE, 0).toFloat(), rotation, w, h,
                            )
                            boxes += TextBox(if (i < text.length) text[i].toString() else "", s[0], s[1], s[2], s[3])
                        }
                        PageText(text, boxes)
                    }
                } finally { textClose.invoke(tp) }
            }
        }

        override fun close() {
            synchronized(LOCK) {
                if (closed) return
                closed = true
                closeDocument.invoke(doc)
            }
        }
    }

    private companion object {
        val LOCK = Any()
        const val FPDF_ERR_PASSWORD = 4L
        const val FPDF_ANNOT = 0x01
        const val FPDF_LCD_TEXT_OFF = 0
        const val FPDFBitmap_BGRA = 4
    }
}
