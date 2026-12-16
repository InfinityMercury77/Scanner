package com.infinityx.scanner.scan

import android.graphics.PointF
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Detecta o quadrilátero de uma folha em uma imagem em tons de cinza.
 * Combina duas estratégias (bordas Canny + limiar de Otsu para papel claro),
 * o que funciona bem sob iluminações diferentes.
 * Retorna 4 cantos normalizados (0..1) na ordem: topo-esq, topo-dir, base-dir, base-esq.
 */
object DocumentDetector {
    private const val WORK_SIDE = 420.0

    private class Quad(val pts: List<Point>, val score: Double)

    fun detect(gray: Mat): List<PointF>? {
        val scale = min(1.0, WORK_SIDE / max(gray.cols(), gray.rows()).toDouble())
        val small = Mat()
        if (scale < 1.0) Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA) else gray.copyTo(small)
        val w = small.cols().toDouble()
        val h = small.rows().toDouble()

        val blur = Mat()
        Imgproc.GaussianBlur(small, blur, Size(5.0, 5.0), 0.0)
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))

        val edges = Mat()
        Imgproc.Canny(blur, edges, 35.0, 110.0)
        Imgproc.dilate(edges, edges, kernel)

        val otsu = Mat()
        Imgproc.threshold(blur, otsu, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        Imgproc.morphologyEx(otsu, otsu, Imgproc.MORPH_OPEN, kernel)
        Imgproc.morphologyEx(otsu, otsu, Imgproc.MORPH_CLOSE, kernel)

        var best: Quad? = null
        for (mask in listOf(edges, otsu)) {
            val q = findBestQuad(mask, w, h)
            if (q != null && (best == null || q.score > best.score)) best = q
        }
        listOf(small, blur, kernel, edges, otsu).forEach { it.release() }

        val found = best ?: return null
        return order(found.pts).map {
            PointF((it.x / w).toFloat().coerceIn(0f, 1f), (it.y / h).toFloat().coerceIn(0f, 1f))
        }
    }

    private fun findBestQuad(mask: Mat, w: Double, h: Double): Quad? {
        val frameArea = w * h
        val contours = ArrayList<MatOfPoint>()
        val work = mask.clone()
        val hier = Mat()
        Imgproc.findContours(work, contours, hier, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        work.release(); hier.release()

        var best: Quad? = null
        for (c in contours) {
            val area = Imgproc.contourArea(c)
            if (area < frameArea * 0.10 || area > frameArea * 0.985) { c.release(); continue }

            val cPts = c.toArray()
            val hullIdx = MatOfInt()
            Imgproc.convexHull(c, hullIdx)
            val hull = MatOfPoint2f(*hullIdx.toArray().map { cPts[it] }.toTypedArray())
            val peri = Imgproc.arcLength(hull, true)

            var quad: List<Point>? = null
            for (eps in doubleArrayOf(0.02, 0.03, 0.045, 0.065)) {
                val approx = MatOfPoint2f()
                Imgproc.approxPolyDP(hull, approx, eps * peri, true)
                if (approx.rows() == 4) { quad = approx.toArray().toList(); break }
            }
            c.release(); hullIdx.release(); hull.release()
            if (quad == null || !plausible(quad)) continue

            val qa = Imgproc.contourArea(MatOfPoint2f(*quad.toTypedArray()))
            if (qa < frameArea * 0.10) continue

            // Penaliza quadriláteros colados nas bordas do quadro (provavelmente o fundo).
            val m = 0.015
            val onBorder = quad.count { it.x < w * m || it.x > w * (1 - m) || it.y < h * m || it.y > h * (1 - m) }
            val score = qa * if (onBorder >= 3) 0.3 else 1.0
            if (best == null || score > best.score) best = Quad(quad, score)
        }
        return best
    }

    private fun plausible(p: List<Point>): Boolean {
        val o = order(p)
        val sides = (0..3).map { dist(o[it], o[(it + 1) % 4]) }
        if (sides.min() < 0.2 * sides.max()) return false
        for (i in 0..3) {
            val a = o[(i + 3) % 4]; val b = o[i]; val c = o[(i + 1) % 4]
            val ux = a.x - b.x; val uy = a.y - b.y
            val vx = c.x - b.x; val vy = c.y - b.y
            val denom = hypot(ux, uy) * hypot(vx, vy)
            if (denom == 0.0) return false
            val ang = Math.toDegrees(acos(((ux * vx + uy * vy) / denom).coerceIn(-1.0, 1.0)))
            if (ang < 40 || ang > 140) return false
        }
        return true
    }

    /** Ordena: topo-esq, topo-dir, base-dir, base-esq. */
    fun order(p: List<Point>): List<Point> {
        val bySum = p.sortedBy { it.x + it.y }
        val byDiff = p.sortedBy { it.y - it.x }
        return listOf(bySum.first(), byDiff.first(), bySum.last(), byDiff.last())
    }

    fun dist(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
}

/** Suaviza os cantos entre frames para a borda acompanhar a folha sem tremer. */
class CornerTracker {
    private var current: List<PointF>? = null
    private var misses = 0

    fun update(det: List<PointF>?): List<PointF>? {
        if (det == null) {
            if (++misses > 5) current = null
            return current
        }
        misses = 0
        val cur = current
        current = if (cur == null) det else {
            val maxD = cur.indices.maxOf { hypot(cur[it].x - det[it].x, cur[it].y - det[it].y) }
            if (maxD > 0.25f) det else {
                val a = if (maxD < 0.01f) 0.2f else 0.55f
                cur.indices.map { PointF(cur[it].x + (det[it].x - cur[it].x) * a, cur[it].y + (det[it].y - cur[it].y) * a) }
            }
        }
        return current
    }

    fun last(): List<PointF>? = current
}
