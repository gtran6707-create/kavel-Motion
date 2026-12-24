package com.kavel.motion

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.graphics.Canvas
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*

class MainActivity : Activity() {
    private lateinit var preview: PreviewView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        preview = findViewById(R.id.preview)
        preview.onSelect = ::refresh

        click(R.id.btnExit) { finish() }
        click(R.id.btnExport) { export() }
        click(R.id.btnBack) { preview.seek(-100) }
        click(R.id.btnNext) { preview.seek(100) }
        click(R.id.btnPlay) {
            preview.playing = !preview.playing
            findViewById<Button>(R.id.btnPlay).text = if (preview.playing) "❚❚" else "▶"
        }
        click(R.id.btnCopy) {
            val s = preview.selected ?: return@click toast("Chưa chọn layer")
            add(s.copy(x = (s.x + 0.06f).coerceAtMost(1f), y = (s.y + 0.06f).coerceAtMost(1f)))
        }
        click(R.id.btnApply) {
            val value = findViewById<EditText>(R.id.input).text.toString().trim()
            if (value.isEmpty()) return@click toast("Nhập chữ trước")
            val s = preview.selected
            if (s?.text != null) { s.text = value; refresh() }
            else add(Layer("Text", text = value))
        }
        click(R.id.btnMedia) { showMedia() }
        click(R.id.btnEffect) { showEffects() }

        findViewById<SeekBar>(R.id.opacity).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, v: Int, fromUser: Boolean) {
                if (fromUser) preview.selected?.opacity = v
                findViewById<TextView>(R.id.opacityLabel).text = "Opacity $v%"
                preview.invalidate()
            }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        load()
        refresh()
    }

    private fun click(id: Int, action: () -> Unit) =
        findViewById<Button>(id).setOnClickListener { action() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun add(layer: Layer) {
        preview.layers.add(layer)
        preview.selected = layer
        refresh()
    }

    private fun refresh() {
        findViewById<TextView>(R.id.hint).visibility =
            if (preview.layers.isEmpty()) TextView.VISIBLE else TextView.GONE
        val chips = findViewById<LinearLayout>(R.id.chips)
        chips.removeAllViews()
        preview.layers.forEachIndexed { i, l ->
            chips.addView(Button(this).apply {
                text = (if (l === preview.selected) "● " else "") + "${i + 1}. ${l.text ?: l.name}"
                setOnClickListener { preview.selected = l; refresh() }
                setOnLongClickListener {   // giữ lâu để xóa
                    preview.layers.removeAt(i)
                    if (preview.selected === l) preview.selected = null
                    refresh()
                    true
                }
            })
        }
        findViewById<SeekBar>(R.id.opacity).progress = preview.selected?.opacity ?: 100
        preview.invalidate()
    }

    private fun showMedia() {
        val row = LinearLayout(this)
        val dialog = AlertDialog.Builder(this).setTitle("Media")
            .setView(HorizontalScrollView(this).apply { addView(row) })
            .setPositiveButton("Chọn ảnh từ máy") { _, _ ->
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }, 1)
            }.create()
        samples.forEach { (name, res) ->
            row.addView(ImageButton(this).apply {
                setImageResource(res)
                contentDescription = name
                setOnClickListener { add(Layer(name, getDrawable(res)!!.mutate(), src = name)); dialog.dismiss() }
            })
        }
        dialog.show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 1 || resultCode != RESULT_OK) return
        try {
            val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1280) d.setTargetSampleSize(longest / 1280 + 1)
            }
            val src = "img_${System.currentTimeMillis()}.png"
            File(filesDir, src).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            add(Layer("Ảnh", BitmapDrawable(resources, bmp), src = src))
        } catch (e: Exception) {
            toast("Không mở được ảnh")
        }
    }

    private fun showEffects() {
        val s = preview.selected ?: return toast("Chưa chọn layer")
        val names = arrayOf("None", "Shake (rung)", "Pop/Scale", "Zoom In", "Pulse (nhịp)", "Glitch (lệch)", "Fade (mờ dần)")
        AlertDialog.Builder(this).setTitle("★ Effect").setItems(names) { _, i ->
            s.effect = Effect.values()[i]
            if (!preview.playing) findViewById<Button>(R.id.btnPlay).performClick()
        }.show()
    }

    private fun export() {
        if (preview.layers.isEmpty()) return toast("Chưa có layer để xuất")
        if (preview.playing) findViewById<Button>(R.id.btnPlay).performClick()
        val sizes = intArrayOf(360, 480, 720, 1080, 1440, 2160)
        fun picker(lo: Int, hi: Int, start: Int, label: (Int) -> String) = NumberPicker(this).apply {
            minValue = lo; maxValue = hi
            displayedValues = Array(hi - lo + 1) { label(it + lo) }
            value = start
        }
        val res = picker(0, 5, 3) { if (sizes[it] == 2160) "4K" else "${sizes[it]}p" }
        val fps = picker(1, 60, 30) { "$it fps" }
        val sec = picker(1, 30, 4) { "$it giây" }
        val row = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER
            listOf(res, fps, sec).forEach { addView(it) }
        }
        AlertDialog.Builder(this).setTitle("Export").setView(row)
            .setPositiveButton("Video MP4") { _, _ ->
                val scene = sceneCopy()
                val wait = AlertDialog.Builder(this).setMessage("Đang xuất video…").setCancelable(false).show()
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                Thread {
                    val result = runCatching { exportVideo(applicationContext, scene, sizes[res.value], fps.value, sec.value) }
                    runOnUiThread {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        if (!isDestroyed) wait.dismiss()
                        toast(if (result.isSuccess) "Đã lưu vào Movies/Kavel" else "Lỗi: máy có thể không hỗ trợ mức này, hãy giảm độ phân giải/fps")
                    }
                }.start()
            }
            .setNeutralButton("Ảnh PNG") { _, _ -> exportImage() }
            .show()
    }

    private fun sceneCopy() = PreviewView(this, null).also { v ->
        v.layers.addAll(preview.layers.map { it.copy(image = it.image?.constantState?.newDrawable()?.mutate()) })
    }

    private fun exportImage() {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "kavel_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kavel")
        }
        try {
            val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
            sceneCopy().render(Canvas(bmp), 1920, 1080, preview.now)
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            contentResolver.openOutputStream(uri)!!.use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            toast("Đã lưu vào Pictures/Kavel")
        } catch (e: Exception) {
            toast("Xuất thất bại")
        }
    }

    private val samples = mapOf("flag" to R.drawable.flag, "ball" to R.drawable.ball,
        "grid" to R.drawable.grid, "star" to R.drawable.star)

    override fun onPause() {
        super.onPause()
        val array = JSONArray()
        preview.layers.forEach {
            array.put(JSONObject().put("name", it.name).put("src", it.src).put("text", it.text)
                .put("x", it.x.toDouble()).put("y", it.y.toDouble())
                .put("opacity", it.opacity).put("effect", it.effect.name))
        }
        getPreferences(MODE_PRIVATE).edit().putString("layers", array.toString()).apply()
    }

    private fun load() {
        val array = JSONArray(getPreferences(MODE_PRIVATE).getString("layers", "[]"))
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val src = o.getString("src")
            val image = samples[src]?.let { getDrawable(it)!!.mutate() }
                ?: if (src.isEmpty()) null else BitmapFactory.decodeFile(File(filesDir, src).path)
                    ?.let { BitmapDrawable(resources, it) } ?: continue
            preview.layers.add(Layer(o.getString("name"), image,
                if (o.has("text")) o.getString("text") else null,
                o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getInt("opacity"),
                Effect.valueOf(o.getString("effect")), src))
        }
        preview.selected = preview.layers.lastOrNull()
    }
}
