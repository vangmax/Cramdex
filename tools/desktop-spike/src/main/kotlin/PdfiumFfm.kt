import java.awt.image.BufferedImage
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_FLOAT
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG
import java.lang.invoke.MethodHandle
import java.nio.file.Path

/**
 * PDFium (the pdfium-binaries build) called through Java's Foreign Function API, so no binding library is needed.
 * Only the few functions Cramdex uses. Not thread safe: PDFium itself is not.
 */
class PdfiumFfm(library: Path) {
    private val linker = Linker.nativeLinker()
    private val lookup = SymbolLookup.libraryLookup(library, Arena.global())

    /** C `unsigned long`: 32 bits on Windows, 64 bits on Linux and macOS. */
    private val ulong = if (System.getProperty("os.name").startsWith("Windows")) JAVA_INT else JAVA_LONG

    private fun fn(name: String, ret: java.lang.foreign.MemoryLayout?, vararg args: java.lang.foreign.MemoryLayout): MethodHandle {
        val sym = lookup.find(name).orElseThrow { IllegalStateException("PDFium has no $name") }
        val d = if (ret == null) FunctionDescriptor.ofVoid(*args) else FunctionDescriptor.of(ret, *args)
        return linker.downcallHandle(sym, d)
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
    private val pageRotation = fn("FPDFPage_GetRotation", JAVA_INT, ADDRESS)
    private val textLoad = fn("FPDFText_LoadPage", ADDRESS, ADDRESS)
    private val textClose = fn("FPDFText_ClosePage", null, ADDRESS)
    private val textCount = fn("FPDFText_CountChars", JAVA_INT, ADDRESS)
    private val textUnicode = fn("FPDFText_GetUnicode", JAVA_INT, ADDRESS, JAVA_INT)
    private val textCharBox = fn("FPDFText_GetCharBox", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS)
    private val bitmapCreate = fn("FPDFBitmap_Create", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT)
    private val bitmapFill = fn("FPDFBitmap_FillRect", JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ulong)
    private val bitmapBuffer = fn("FPDFBitmap_GetBuffer", ADDRESS, ADDRESS)
    private val bitmapStride = fn("FPDFBitmap_GetStride", JAVA_INT, ADDRESS)
    private val bitmapDestroy = fn("FPDFBitmap_Destroy", null, ADDRESS)
    private val renderPage = fn("FPDF_RenderPageBitmap", null, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT)

    init { initLibrary.invoke() }

    data class CharBox(val ch: Int, val left: Double, val top: Double, val right: Double, val bottom: Double)
    data class Page(val width: Float, val height: Float, val rotation: Int, val chars: List<CharBox>) {
        val text: String get() = buildString { chars.forEach { appendCodePoint(it.ch) } }
    }

    inner class Document(file: Path) : AutoCloseable {
        private val doc: MemorySegment = Arena.ofConfined().use { a ->
            val d = loadDocument.invoke(a.allocateFrom(file.toString()), MemorySegment.NULL) as MemorySegment
            if (d == MemorySegment.NULL) error("PDFium cannot open $file (error ${getLastError.invoke()})")
            d
        }
        val pageCount: Int = getPageCount.invoke(doc) as Int

        private inline fun <T> page(index: Int, block: (MemorySegment) -> T): T {
            val p = loadPage.invoke(doc, index) as MemorySegment
            if (p == MemorySegment.NULL) error("page ${index + 1} cannot be opened")
            try { return block(p) } finally { closePage.invoke(p) }
        }

        fun text(index: Int): Page = page(index) { p ->
            val tp = textLoad.invoke(p) as MemorySegment
            try {
                val n = textCount.invoke(tp) as Int
                val chars = ArrayList<CharBox>(n)
                Arena.ofConfined().use { a ->
                    val l = a.allocate(JAVA_DOUBLE); val r = a.allocate(JAVA_DOUBLE)
                    val b = a.allocate(JAVA_DOUBLE); val t = a.allocate(JAVA_DOUBLE)
                    for (i in 0 until n) {
                        val u = textUnicode.invoke(tp, i) as Int
                        textCharBox.invoke(tp, i, l, r, b, t)
                        chars += CharBox(u, l.get(JAVA_DOUBLE, 0), t.get(JAVA_DOUBLE, 0), r.get(JAVA_DOUBLE, 0), b.get(JAVA_DOUBLE, 0))
                    }
                }
                Page(pageWidth.invoke(p) as Float, pageHeight.invoke(p) as Float, pageRotation.invoke(p) as Int, chars)
            } finally { textClose.invoke(tp) }
        }

        /** Draws a page on white, [width] pixels wide, keeping its aspect. */
        fun render(index: Int, width: Int): BufferedImage = page(index) { p ->
            val w = pageWidth.invoke(p) as Float
            val h = pageHeight.invoke(p) as Float
            val height = (width * h / w).toInt().coerceAtLeast(1)
            val bmp = bitmapCreate.invoke(width, height, 0) as MemorySegment
            try {
                val white: Any = if (ulong == JAVA_INT) 0xFFFFFFFF.toInt() else 0xFFFFFFFFL
                bitmapFill.invoke(bmp, 0, 0, width, height, white)
                renderPage.invoke(bmp, p, 0, 0, width, height, 0, FPDF_ANNOT)
                val stride = bitmapStride.invoke(bmp) as Int
                val buf = (bitmapBuffer.invoke(bmp) as MemorySegment).reinterpret(stride.toLong() * height)
                val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
                val row = IntArray(width)
                for (y in 0 until height) {
                    // BGRA bytes, read as a little-endian int, are 0xAARRGGBB.
                    MemorySegment.copy(buf, JAVA_INT, y.toLong() * stride, row, 0, width)
                    img.setRGB(0, y, width, 1, row, 0, width)
                }
                img
            } finally { bitmapDestroy.invoke(bmp) }
        }

        override fun close() { closeDocument.invoke(doc) }
    }

    private companion object { const val FPDF_ANNOT = 0x01 }
}
