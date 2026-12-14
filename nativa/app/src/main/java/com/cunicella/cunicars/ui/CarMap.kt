package com.cunicella.cunicars.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cunicella.cunicars.core.Position
import com.cunicella.cunicars.core.Vehicle
import com.cunicella.cunicars.core.VehicleState
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/** Mapa oscuro de CARTO: combina con el fondo de la app. */
private val CartoDark = XYTileSource(
    "CartoDark", 0, 20, 256, ".png",
    arrayOf("https://a.basemaps.cartocdn.com/dark_all/", "https://b.basemaps.cartocdn.com/dark_all/", "https://c.basemaps.cartocdn.com/dark_all/"),
    "© OpenStreetMap · © CARTO",
)

/** Qué dibujar además de los autos. */
data class MapExtras(
    val route: List<Position> = emptyList(),
    val stops: List<Pair<Double, Double>> = emptyList(),
    /** Cambia este número para volver a encuadrar todo. */
    val fitKey: Any? = null,
    /** Si no es null, centra en este auto. */
    val focusId: Long? = null,
)

@Composable
fun CarMap(
    vehicles: List<Vehicle>,
    modifier: Modifier = Modifier,
    extras: MapExtras = MapExtras(),
    bigLabels: Boolean = false,
    onVehicle: (Vehicle) -> Unit = {},
) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { MapHolder() }
    val map = remember {
        Configuration.getInstance().userAgentValue = ctx.packageName
        Configuration.getInstance().osmdroidBasePath = ctx.cacheDir
        Configuration.getInstance().osmdroidTileCache = ctx.cacheDir.resolve("tiles")
        MapView(ctx).apply {
            setTileSource(CartoDark)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            setBackgroundColor(0xFF0D1219.toInt())
            overlayManager.tilesOverlay.loadingBackgroundColor = 0xFF0D1219.toInt()
            overlayManager.tilesOverlay.loadingLineColor = 0xFF151C26.toInt()
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(-34.60, -58.38))
        }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); map.onDetach() }
    }
    AndroidView(factory = { map }, modifier = modifier, update = { m ->
        holder.draw(m, ctx, vehicles, extras, bigLabels, onVehicle)
    })
}

private class MapHolder {
    var lastFit: Any? = Unit
    var lastFocus: Long? = null

    fun draw(m: MapView, ctx: Context, vehicles: List<Vehicle>, extras: MapExtras, big: Boolean, onVehicle: (Vehicle) -> Unit) {
        m.overlays.clear()
        val density = ctx.resources.displayMetrics.density
        if (extras.route.size > 1) {
            val line = Polyline(m).apply {
                setPoints(extras.route.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = 0xFF86A0FF.toInt()
                outlinePaint.strokeWidth = 5f * density
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.isAntiAlias = true
                infoWindow = null
            }
            m.overlays.add(line)
        }
        extras.stops.forEachIndexed { i, (lat, lon) ->
            m.overlays.add(Marker(m).apply {
                position = GeoPoint(lat, lon)
                icon = BitmapDrawable(ctx.resources, numberDot(i + 1, density))
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                infoWindow = null
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        val located = vehicles.filter { it.hasLocation }
        located.forEach { v ->
            val p = v.position!!
            m.overlays.add(Marker(m).apply {
                position = GeoPoint(p.latitude, p.longitude)
                icon = BitmapDrawable(ctx.resources, carPin(v, density, big))
                setAnchor(Marker.ANCHOR_CENTER, 0.36f)
                infoWindow = null
                setOnMarkerClickListener { _, _ -> onVehicle(v); true }
            })
        }
        m.invalidate()

        val focus = extras.focusId?.let { id -> located.firstOrNull { it.id == id } }
        if (focus != null && extras.focusId != lastFocus) {
            lastFocus = extras.focusId
            m.controller.animateTo(GeoPoint(focus.position!!.latitude, focus.position!!.longitude), 16.0, 600L)
            return
        }
        if (extras.focusId == null) lastFocus = null
        if (extras.fitKey != lastFit) {
            val pts = if (extras.route.size > 1) extras.route.map { GeoPoint(it.latitude, it.longitude) }
            else located.map { GeoPoint(it.position!!.latitude, it.position!!.longitude) }
            if (pts.isEmpty()) return
            lastFit = extras.fitKey
            m.post {
                if (pts.size == 1) { m.controller.setZoom(16.0); m.controller.setCenter(pts[0]) }
                else {
                    val box = BoundingBox.fromGeoPointsSafe(pts)
                    val padded = box.increaseByScale(1.35f)
                    m.zoomToBoundingBox(padded, false)
                    if (m.zoomLevelDouble > 17.0) m.controller.setZoom(17.0)
                }
            }
        }
    }
}

/** Pin del auto: círculo del color del estado con flecha si anda, y el nombre abajo. */
private fun carPin(v: Vehicle, density: Float, big: Boolean): Bitmap {
    val r = (if (big) 15f else 12f) * density
    val text = v.name
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6EBF2.toInt(); textSize = (if (big) 15f else 12f) * density
        typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    val tw = tp.measureText(text)
    val w = maxOf(r * 2 + 8 * density, tw + 16 * density).toInt()
    val labelH = tp.textSize + 10 * density
    val h = (r * 2 + 8 * density + labelH).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = w / 2f
    val cy = r + 4 * density
    val color = v.state.tone.argb()
    val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; alpha = 70 }
    c.drawCircle(cx, cy, r + 4 * density, halo)
    c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFF0D1219.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.5f * density })
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFF0D1219.toInt() }
    if (v.state == VehicleState.MOVING) {
        c.save(); c.rotate((v.position?.course ?: 0.0).toFloat(), cx, cy)
        val a = r * 0.62f
        c.drawPath(Path().apply { moveTo(cx, cy - a); lineTo(cx + a * 0.75f, cy + a * 0.7f); lineTo(cx, cy + a * 0.3f); lineTo(cx - a * 0.75f, cy + a * 0.7f); close() }, ink)
        c.restore()
    } else {
        c.drawCircle(cx, cy, r * 0.32f, ink)
    }
    val top = cy + r + 6 * density
    val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xE6151C26.toInt() }
    c.drawRoundRect(cx - tw / 2 - 7 * density, top, cx + tw / 2 + 7 * density, top + labelH - 2 * density, 8 * density, 8 * density, bg)
    c.drawText(text, cx, top + tp.textSize + 2 * density, tp)
    return bmp
}

private fun numberDot(n: Int, density: Float): Bitmap {
    val r = 10f * density
    val bmp = Bitmap.createBitmap((r * 2 + 2).toInt(), (r * 2 + 2).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawCircle(r + 1, r + 1, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2A54E.toInt() })
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D1219.toInt(); textSize = 11f * density; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    c.drawText(n.toString(), r + 1, r + 1 + tp.textSize * 0.36f, tp)
    return bmp
}
