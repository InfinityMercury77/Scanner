package com.infinityx.scanner.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import androidx.exifinterface.media.ExifInterface
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.max
import kotlin.math.min

object ImageProcessor {

    /** Correção de perspectiva: endireita o documento a partir dos 4 cantos normalizados. */
    fun warp(src: Bitmap, corners: List<PointF>): Bitmap {
        val w = src.width.toDouble(); val h = src.height.toDouble()
        val p = corners.map { Point(it.x * w, it.y * h) }
        val (tl, tr, br, bl) = p
        var outW = max(DocumentDetector.dist(tl, tr), DocumentDetector.dist(bl, br))
        var outH = max(DocumentDetector.dist(tl, bl), DocumentDetector.dist(tr, br))
        val k = min(1.0, 2600.0 / max(outW, outH))
        outW = max(2.0, outW * k); outH = max(2.0, outH * k)

        val srcMat = Mat(); Utils.bitmapToMat(src, srcMat)
        val from = MatOfPoint2f(tl, tr, br, bl)
        val to = MatOfPoint2f(Point(0.0, 0.0), Point(outW - 1, 0.0), Point(outW - 1, outH - 1), Point(0.0, outH - 1))
        val m = Imgproc.getPerspectiveTransform(from, to)
        val out = Mat()
        Imgproc.warpPerspective(srcMat, out, m, Size(outW, outH), Imgproc.INTER_CUBIC, Core.BORDER_REPLICATE)
        val bmp = matToBitmap(out)
        listOf(srcMat, from, to, m, out).forEach { it.release() }
        return bmp
    }

    fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) return src
        val rgba = Mat(); Utils.bitmapToMat(src, rgba)
        val rgb = Mat(); Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val result = Mat()
        when (filter) {
            ScanFilter.COLOR -> {
                val flat = flattenIllumination(rgb)
                flat.convertTo(result, -1, 1.10, -6.0)
                flat.release()
            }
            else -> {
                val gray = Mat(); Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
                val flat = flattenIllumination(gray)
                Imgproc.medianBlur(flat, flat, 3)
                var block = (max(src.width, src.height) / 50) or 1
                block = max(31, block)
                Imgproc.adaptiveThreshold(flat, result, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 12.0)
                gray.release(); flat.release()
            }
        }
        val bmp = matToBitmap(result)
        listOf(rgba, rgb, result).forEach { it.release() }
        return bmp
    }

    /** Remove sombras e iluminação irregular dividindo pela estimativa do "fundo" da página. */
    private fun flattenIllumination(src: Mat): Mat {
        val small = Mat()
        Imgproc.resize(src, small, Size(), 0.125, 0.125, Imgproc.INTER_AREA)
        Imgproc.dilate(small, small, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0)))
        Imgproc.GaussianBlur(small, small, Size(15.0, 15.0), 0.0)
        val bg = Mat()
        Imgproc.resize(small, bg, src.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val out = Mat()
        Core.divide(src, bg, out, 255.0)
        small.release(); bg.release()
        return out
    }

    private fun matToBitmap(m: Mat): Bitmap {
        val bmp = Bitmap.createBitmap(m.cols(), m.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(m, bmp)
        return bmp
    }

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return src
        val mx = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, mx, true)
    }

    fun loadScaled(path: String, maxSide: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("Não foi possível ler a imagem")
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxSide) return bmp
        val s = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
    }

    /** Carrega a foto respeitando a orientação EXIF. */
    fun decodeCapture(file: File, maxSide: Int): Bitmap {
        val bmp = loadScaled(file.absolutePath, maxSide)
        val deg = when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        return rotate(bmp, deg)
    }
}

object ScanPipeline {
    /** Foto -> detecta folha em alta resolução -> recorta e corrige perspectiva. */
    fun processCapture(file: File, fallback: List<PointF>?): Bitmap {
        val bmp = ImageProcessor.decodeCapture(file, 3000)
        val corners = runCatching {
            val rgba = Mat(); Utils.bitmapToMat(bmp, rgba)
            val gray = Mat(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            val c = DocumentDetector.detect(gray)
            rgba.release(); gray.release()
            c
        }.getOrNull() ?: fallback
        return if (corners != null) ImageProcessor.warp(bmp, corners) else bmp
    }
}

object PageRenderer {
    fun render(page: ScanPage, maxSide: Int): Bitmap {
        var b = ImageProcessor.loadScaled(page.path, maxSide)
        if (page.rotation != 0) b = ImageProcessor.rotate(b, page.rotation)
        return ImageProcessor.applyFilter(b, page.filter)
    }
}
