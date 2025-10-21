
package com.lunastudio.mobile

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(this) }
    }
}

@Composable
fun App(ctx: Context) {
    var baseUrl by remember { mutableStateOf(Preferences.getString(ctx, "baseUrl", "http://192.168.0.10:7860")) }
    var mode by remember { mutableStateOf("txt2img") }
    var prompt by remember { mutableStateOf(TextFieldValue("ultra-detailed portrait, soft lighting")) }
    var negative by remember { mutableStateOf(TextFieldValue("")) }
    var steps by remember { mutableStateOf(20) }
    var cfg by remember { mutableStateOf(7.0f) }
    var sampler by remember { mutableStateOf("Euler a") }
    var width by remember { mutableStateOf(512) }
    var height by remember { mutableStateOf(768) }
    var denoise by remember { mutableStateOf(0.5f) }
    var seed by remember { mutableStateOf("-1") }
    var batchCount by remember { mutableStateOf(1) }
    var faceRestore by remember { mutableStateOf(false) }
    var hiresFix by remember { mutableStateOf(false) }
    var hiresDenoise by remember { mutableStateOf(0.5f) }
    var hiresUpscale by remember { mutableStateOf(1.5f) }

    var models by remember { mutableStateOf(listOf<String>()) }
    var selectedModel by remember { mutableStateOf<String?>(null) }

    var loras by remember { mutableStateOf(listOf<String>()) }
    var selectedLoras by remember { mutableStateOf(mutableSetOf<String>()) }
    var loraWeight by remember { mutableStateOf("0.8") }

    var controlNetEnabled by remember { mutableStateOf(false) }
    var controlModel by remember { mutableStateOf<String?>(null) }
    var controlWeight by remember { mutableStateOf("1.0") }

    var initUri by remember { mutableStateOf<Uri?>(null) }
    var lastImage by remember { mutableStateOf<Uri?>(null) }
    var history by remember { mutableStateOf(listOf<Uri>()) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) initUri = uri }

    fun refreshModels() { scope.launch(Dispatchers.IO) { val m = Api.fetchModels(baseUrl); models = m; if (selectedModel==null && m.isNotEmpty()) selectedModel = m.first() } }
    fun refreshLoras() { scope.launch(Dispatchers.IO) { loras = Api.fetchLoras(baseUrl) } }
    fun refreshControlModels() { scope.launch(Dispatchers.IO) { val list = Api.fetchControlModels(baseUrl); if (list.isNotEmpty()) controlModel = list.first() } }

    LaunchedEffect(Unit) { refreshModels(); refreshLoras(); refreshControlModels() }

    var presets by remember { mutableStateOf(Presets.loadAll(ctx)) }
    var newPresetName by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Luna Studio Mobile v1.5") }) }) { padding ->
        LazyColumn(Modifier.padding(padding).padding(16.dp)) {
            item {
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("SD WebUI URL (ej. http://192.168.0.10:7860)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row {
                    FilterChip(selected = mode=="txt2img", onClick = { mode="txt2img" }, label = { Text("txt2img") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = mode=="img2img", onClick = { mode="img2img" }, label = { Text("img2img") })
                }
                Spacer(Modifier.height(8.dp))
            }
            item {
                Row {
                    OutlinedTextField(value = selectedModel ?: "", onValueChange = { selectedModel = it }, label = { Text("Checkpoint") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    Button(onClick = { refreshModels() }) { Text("Refrescar") }
                }
                Spacer(Modifier.height(8	dp))
                Text("LoRAs (multiselección):")
                if (loras.isEmpty()) Text("No hay LoRAs (Refrescar)") else {
                    Column {
                        loras.take(12).forEach { name ->
                            val sel = selectedLoras.contains(name)
                            FilterChip(selected = sel, onClick = {
                                if (sel) selectedLoras.remove(name) else selectedLoras.add(name)
                                selectedLoras = selectedLoras.toMutableSet()
                            }, label = { Text(name) })
                            Spacer(Modifier.height(4	dp))
                        }
                    }
                }
                OutlinedTextField(value = loraWeight, onValueChange = { loraWeight = it }, label = { Text("Peso LoRA (ej. 0.8)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8	dp))
            }
            if (mode == "img2img") {
                item {
                    Row {
                        Button(onClick = { pickImage.launch(arrayOf("image/*")) }) { Text(if (initUri==null) "Elegir imagen base" else "Cambiar imagen base") }
                        Spacer(Modifier.width(12	dp))
                        initUri?.let { AsyncImage(model = it, contentDescription = "init", modifier = Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8	dp))
                }
            }
            item {
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Prompt") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8	dp))
                OutlinedTextField(value = negative, onValueChange = { negative = it }, label = { Text("Negative prompt") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8	dp))
                Row {
                    OutlinedTextField(value = steps.toString(), onValueChange = { v -> v.toIntOrNull()?.let { steps = it.coerceIn(1, 150) } }, label = { Text("Steps") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    OutlinedTextField(value = cfg.toString(), onValueChange = { v -> v.toFloatOrNull()?.let { cfg = it.coerceIn(1f, 20f) } }, label = { Text("CFG") }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8	dp))
                Row {
                    OutlinedTextField(value = sampler, onValueChange = { sampler = it }, label = { Text("Sampler") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    OutlinedTextField(value = width.toString(), onValueChange = { v -> v.toIntOrNull()?.let { width = it.coerceIn(256, 1536) } }, label = { Text("W") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    OutlinedTextField(value = height.toString(), onValueChange = { v -> v.toIntOrNull()?.let { height = it.coerceIn(256, 1536) } }, label = { Text("H") }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8	dp))
                if (mode == "img2img") {
                    Row {
                        OutlinedTextField(value = denoise.toString(), onValueChange = { v -> v.toFloatOrNull()?.let { denoise = it.coerceIn(0f, 1f) } }, label = { Text("Denoise") }, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8	dp))
                        OutlinedTextField(value = seed, onValueChange = { seed = it }, label = { Text("Seed (-1 rand)") }, modifier = Modifier.weight(1f))
                    }
                } else {
                    OutlinedTextField(value = seed, onValueChange = { seed = it }, label = { Text("Seed (-1 rand)") }, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8	dp))
                Row {
                    OutlinedTextField(value = batchCount.toString(), onValueChange = { v -> v.toIntOrNull()?.let { batchCount = it.coerceIn(1, 8) } }, label = { Text("Batch count") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    Row(Modifier.weight(1f)) {
                        AssistChip(onClick = { faceRestore = !faceRestore }, label = { Text(if (faceRestore) "Face restore: ON" else "Face restore: OFF") })
                        Spacer(Modifier.width(8	dp))
                        AssistChip(onClick = { hiresFix = !hiresFix }, label = { Text(if (hiresFix) "Hires fix: ON" else "Hires fix: OFF") })
                    }
                }
                if (hiresFix) {
                    Spacer(Modifier.height(8	dp))
                    Row {
                        OutlinedTextField(value = hiresDenoise.toString(), onValueChange = { v -> v.toFloatOrNull()?.let { hiresDenoise = it.coerceIn(0f, 1f) } }, label = { Text("HR Denoise") }, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8	dp))
                        OutlinedTextField(value = hiresUpscale.toString(), onValueChange = { v -> v.toFloatOrNull()?.let { hiresUpscale = it.coerceIn(1f, 4f) } }, label = { Text("HR Upscale") }, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8	dp))
            }
            item {
                Row {
                    AssistChip(onClick = { controlNetEnabled = !controlNetEnabled }, label = { Text(if (controlNetEnabled) "ControlNet: ON" else "ControlNet: OFF") })
                    Spacer(Modifier.width(8	dp))
                    OutlinedTextField(value = controlModel ?: "", onValueChange = { controlModel = it }, label = { Text("Control model") }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8	dp))
                OutlinedTextField(value = controlWeight, onValueChange = { controlWeight = it }, label = { Text("Control weight") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8	dp))
            }
            item {
                Text("Presets")
                var localPresets = presets
                if (localPresets.isEmpty()) {
                    Text("No hay presets guardados")
                } else {
                    localPresets.forEach { p ->
                        Row {
                            Text(p.name, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                p.applyTo(
                                    { mode = it }, { prompt = TextFieldValue(it) }, { negative = TextFieldValue(it) },
                                    { steps = it }, { cfg = it.toFloat() }, { sampler = it }, { width = it },
                                    { height = it }, { denoise = it.toFloat() }, { seed = it },
                                    { batchCount = it }, { faceRestore = it }, { hiresFix = it },
                                    { hiresDenoise = it.toFloat() }, { hiresUpscale = it.toFloat() },
                                    { selectedModel = it }, { selectedLoras = it.toMutableSet() }, { loraWeight = it },
                                    { controlNetEnabled = it }, { controlModel = it }, { controlWeight = it }
                                )
                                status = "Preset aplicado"
                            }) { Text("Aplicar") }
                            TextButton(onClick = { Presets.delete(ctx, p.name); presets = Presets.loadAll(ctx) }) { Text("Borrar") }
                        }
                    }
                }
                Row {
                    OutlinedTextField(value = newPresetName, onValueChange = { newPresetName = it }, label = { Text("Nombre preset") }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8	dp))
                    Button(onClick = {
                        val ok = Presets.save(ctx, Preset.fromInputs(
                            name = if (newPresetName.isBlank()) "preset_${System.currentTimeMillis()}" else newPresetName,
                            mode = mode, prompt = prompt.text, negative = negative.text, steps = steps, cfg = cfg.toDouble(),
                            sampler = sampler, w = width, h = height, denoise = denoise.toDouble(),
                            seed = seed, batch = batchCount, face = faceRestore, hires = hiresFix,
                            hrD = hiresDenoise.toDouble(), hrU = hiresUpscale.toDouble(),
                            model = selectedModel, loras = selectedLoras.toList(), loraW = loraWeight,
                            cnEnabled = controlNetEnabled, cnModel = controlModel, cnWeight = controlWeight
                        ))
                        presets = Presets.loadAll(ctx)
                        status = if (ok) "Preset guardado" else "Error guardando"
                    }) { Text("Guardar") }
                }
                Spacer(Modifier.height(12	dp))
            }
            item {
                Button(onClick = {
                    val promptFull = prompt.text + buildLoraSuffix(selectedLoras.toList(), loraWeight)
                    val neg = negative.text
                    val base = baseUrl
                    val model = selectedModel
                    val cnE = controlNetEnabled
                    val cnM = controlModel
                    val cnW = controlWeight
                    val iUri = initUri
                    status = "Generando…"
                    (rememberCoroutineScope()).launch(Dispatchers.IO) {
                        val uris = if (mode == "txt2img")
                            Api.txt2imgSaveAll(ctx, base, promptFull, neg, steps, cfg.toDouble(), sampler, width, height, seed, batchCount, faceRestore, hiresFix, hiresDenoise.toDouble(), hiresUpscale.toDouble(), model, cnE, cnM, cnW)
                        else
                            Api.img2imgSaveAll(ctx, base, promptFull, neg, steps, cfg.toDouble(), sampler, width, height, denoise.toDouble(), seed, batchCount, faceRestore, hiresFix, hiresDenoise.toDouble(), hiresUpscale.toDouble(), iUri, model, cnE, cnM, cnW)
                        if (uris.isNotEmpty()) { lastImage = uris.first(); history = uris + history; status = "Guardado(s) en Galería: ${uris.size}" }
                        else status = "Error"
                    }
                }) { Text("Generar") }
                Spacer(Modifier.height(12	dp))
                Text(status)
                Spacer(Modifier.height(12	dp))
            }
            item {
                lastImage?.let {
                    Row { Button(onClick = { shareImage(ctx, it) }) { Text("Compartir última") } }
                    Spacer(Modifier.height(8	dp))
                    AsyncImage(model = it, contentDescription = "preview", modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12	dp))
                }
            }
            items(history) { uri ->
                AsyncImage(model = uri, contentDescription = "hist", modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12	dp))
            }
            item { Spacer(Modifier.height(64	dp)) }
        }
    }
}

fun shareImage(ctx: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(intent, "Compartir imagen"))
}

fun buildLoraSuffix(loras: List<String>, weightStr: String): String {
    val w = weightStr.toDoubleOrNull() ?: 0.8
    val sb = StringBuilder()
    for (name in loras) if (name.isNotBlank()) sb.append(" <lora:").append(name.trim()).append(":").append(w).append(">")
    return sb.toString()
}

object Preferences {
    fun getString(ctx: Context, key: String, def: String): String {
        val sp = ctx.getSharedPreferences("luna_prefs", Context.MODE_PRIVATE)
        return sp.getString(key, def) ?: def
    }
    fun putString(ctx: Context, key: String, v: String) {
        val sp = ctx.getSharedPreferences("luna_prefs", Context.MODE_PRIVATE)
        sp.edit().putString(key, v).apply()
    }
}

data class Preset(
    val name: String, val mode: String, val prompt: String, val negative: String,
    val steps: Int, val cfg: Double, val sampler: String, val w: Int, val h: Int,
    val denoise: Double, val seed: String, val batch: Int, val face: Boolean, val hires: Boolean,
    val hrD: Double, val hrU: Double, val model: String?, val loras: List<String>, val loraW: String,
    val cnEnabled: Boolean, val cnModel: String?, val cnWeight: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("mode", mode); put("prompt", prompt); put("negative", negative)
        put("steps", steps); put("cfg", cfg); put("sampler", sampler); put("w", w); put("h", h)
        put("denoise", denoise); put("seed", seed); put("batch", batch); put("face", face); put("hires", hires)
        put("hrD", hrD); put("hrU", hrU); put("model", model ?: JSONObject.NULL)
        put("loras", JSONArray(loras)); put("loraW", loraW)
        put("cnEnabled", cnEnabled); put("cnModel", cnModel ?: JSONObject.NULL); put("cnWeight", cnWeight)
    }
    fun applyTo(
        modeSetter:(String)->Unit, promptSetter:(String)->Unit, negativeSetter:(String)->Unit,
        stepsSetter:(Int)->Unit, cfgSetter:(Double)->Unit, samplerSetter:(String)->Unit,
        widthSetter:(Int)->Unit, heightSetter:(Int)->Unit, denoiseSetter:(Double)->Unit,
        seedSetter:(String)->Unit, batchSetter:(Int)->Unit, faceSetter:(Boolean)->Unit,
        hiresSetter:(Boolean)->Unit, hrDSetter:(Double)->Unit, hrUSetter:(Double)->Unit,
        modelSetter:(String?)->Unit, lorasSetter:(Set<String>)->Unit, loraWSetter:(String)->Unit,
        cnEnabledSetter:(Boolean)->Unit, cnModelSetter:(String?)->Unit, cnWeightSetter:(String)->Unit
    ) {
        modeSetter(mode); promptSetter(prompt); negativeSetter(negative); stepsSetter(steps); cfgSetter(cfg);
        samplerSetter(sampler); widthSetter(w); heightSetter(h); denoiseSetter(denoise); seedSetter(seed);
        batchSetter(batch); faceSetter(face); hiresSetter(hires); hrDSetter(hrD); hrUSetter(hrU);
        modelSetter(model); lorasSetter(loras.toSet()); loraWSetter(loraW);
        cnEnabledSetter(cnEnabled); cnModelSetter(cnModel); cnWeightSetter(cnWeight);
    }
    companion object {
        fun fromInputs(name:String, mode:String, prompt:String, negative:String, steps:Int, cfg:Double, sampler:String, w:Int, h:Int, denoise:Double, seed:String, batch:Int, face:Boolean, hires:Boolean, hrD:Double, hrU:Double, model:String?, loras:List<String>, loraW:String, cnEnabled:Boolean, cnModel:String?, cnWeight:String) =
            Preset(name, mode, prompt, negative, steps, cfg, sampler, w, h, denoise, seed, batch, face, hires, hrD, hrU, model, loras, loraW, cnEnabled, cnModel, cnWeight)
    }
}

object Presets {
    private const val KEY = "presets_v15"
    fun loadAll(ctx: Context): List<Preset> = try {
        val txt = Preferences.getString(ctx, KEY, "[]")
        val arr = JSONArray(txt)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Preset(
                name = o.optString("name","preset"),
                mode = o.optString("mode","txt2img"),
                prompt = o.optString("prompt",""),
                negative = o.optString("negative",""),
                steps = o.optInt("steps",20),
                cfg = o.optDouble("cfg",7.0),
                sampler = o.optString("sampler","Euler a"),
                w = o.optInt("w",512),
                h = o.optInt("h",768),
                denoise = o.optDouble("denoise",0.5),
                seed = o.optString("seed","-1"),
                batch = o.optInt("batch",1),
                face = o.optBoolean("face",false),
                hires = o.optBoolean("hires",false),
                hrD = o.optDouble("hrD",0.5),
                hrU = o.optDouble("hrU",1.5),
                model = if (o.isNull("model")) null else o.getString("model"),
                loras = (o.optJSONArray("loras") ?: JSONArray()).let { j -> (0 until j.length()).map { k -> j.getString(k) } },
                loraW = o.optString("loraW","0.8"),
                cnEnabled = o.optBoolean("cnEnabled", false),
                cnModel = if (o.isNull("cnModel")) null else o.getString("cnModel"),
                cnWeight = o.optString("cnWeight","1.0")
            )
        }
    } catch (e: Throwable) { emptyList() }

    fun save(ctx: Context, p: Preset): Boolean = try {
        val arr = JSONArray(); val current = loadAll(ctx); arr.put(p.toJson()); current.forEach { arr.put(it.toJson()) }
        Preferences.putString(ctx, KEY, arr.toString()); true
    } catch (e: Throwable) { false }

    fun delete(ctx: Context, name: String): Boolean = try {
        val list = loadAll(ctx).filter { it.name != name }
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        Preferences.putString(ctx, KEY, arr.toString()); true
    } catch (e: Throwable) { false }
}

object Api {
    private val client = OkHttpClient.Builder().readTimeout(420, TimeUnit.SECONDS).build()

    fun fetchModels(baseUrl: String): List<String> = try {
        val req = Request.Builder().url("$baseUrl/sdapi/v1/sd-models").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val arr = JSONArray(resp.body?.string() ?: "[]")
            (0 until arr.length()).map { i -> arr.getJSONObject(i).optString("model_name","") }.filter { it.isNotBlank() }
        }
    } catch (_: Throwable) { emptyList() }

    fun fetchLoras(baseUrl: String): List<String> = try {
        val req = Request.Builder().url("$baseUrl/sdapi/v1/loras").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val arr = JSONArray(resp.body?.string() ?: "[]")
            (0 until arr.length()).map { i -> arr.getJSONObject(i).optString("name","") }.filter { it.isNotBlank() }
        }
    } catch (_: Throwable) { emptyList() }

    fun fetchControlModels(baseUrl: String): List<String> = try {
        val req = Request.Builder().url("$baseUrl/controlnet/model_list").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val obj = JSONObject(resp.body?.string() ?: "{}")
            val arr = obj.optJSONArray("model_list") ?: JSONArray()
            (0 until arr.length()).map { i -> arr.getString(i) }
        }
    } catch (_: Throwable) { emptyList() }

    fun txt2imgSaveAll(ctx: Context, baseUrl: String, prompt: String, negative: String, steps: Int, cfg: Double, sampler: String, w: Int, h: Int, seedStr: String, nIter: Int, faceRestore: Boolean, hires: Boolean, hrD: Double, hrU: Double, model: String?, cnEnabled: Boolean, cnModel: String?, cnWeight: String): List<Uri> {
        val url = "$baseUrl/sdapi/v1/txt2img"
        val seed = seedStr.toLongOrNull() ?: -1L
        val payload = JSONObject().apply {
            put("prompt", prompt); put("negative_prompt", negative)
            put("steps", steps); put("cfg_scale", cfg); put("sampler_name", sampler)
            put("width", w); put("height", h); put("seed", seed)
            put("n_iter", nIter); put("restore_faces", faceRestore)
            if (hires) { put("enable_hr", true); put("hr_scale", hrU); put("denoising_strength", hrD) }
            if (model != null) {
                put("override_settings", JSONObject().put("sd_model_checkpoint", model))
                put("override_settings_restore_afterwards", true)
            }
            if (cnEnabled && cnModel != null) {
                put("alwayson_scripts", JSONObject().put("controlnet", JSONObject().put("args", JSONArray().put(
                    JSONObject().put("enabled", true).put("model", cnModel).put("weight", (cnWeight.toDoubleOrNull() ?: 1.0))
                ))))
            }
        }.toString()
        val req = Request.Builder().url(url).post(payload.toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = JSONObject(body).optJSONArray("images") ?: return emptyList()
            val out = mutableListOf<Uri>()
            for (i in 0 until arr.length()) {
                val b64 = arr.getString(i)
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                savePng(ctx, bytes)?.let { out.add(it) }
            }
            return out
        }
    }

    fun img2imgSaveAll(ctx: Context, baseUrl: String, prompt: String, negative: String, steps: Int, cfg: Double, sampler: String, w: Int, h: Int, denoise: Double, seedStr: String, nIter: Int, faceRestore: Boolean, hires: Boolean, hrD: Double, hrU: Double, initUri: Uri?, model: String?, cnEnabled: Boolean, cnModel: String?, cnWeight: String): List<Uri> {
        if (initUri == null) return emptyList()
        val initBytes = try { ctx.contentResolver.openInputStream(initUri)?.use { it.readBytes() } } catch (_: Throwable) { null } ?: return emptyList()
        val b64img = android.util.Base64.encodeToString(initBytes, android.util.Base64.NO_WRAP)
        val url = "$baseUrl/sdapi/v1/img2img"
        val seed = seedStr.toLongOrNull() ?: -1L
        val payload = JSONObject().apply {
            put("prompt", prompt); put("negative_prompt", negative)
            put("steps", steps); put("cfg_scale", cfg); put("sampler_name", sampler)
            put("width", w); put("height", h); put("denoising_strength", denoise)
            put("seed", seed); put("n_iter", nIter); put("restore_faces", faceRestore)
            put("init_images", JSONArray().put(b64img))
            if (hires) { put("enable_hr", true); put("hr_scale", hrU); put("denoising_strength", hrD) }
            if (model != null) {
                put("override_settings", JSONObject().put("sd_model_checkpoint", model))
                put("override_settings_restore_afterwards", true)
            }
            if (cnEnabled && cnModel != null) {
                put("alwayson_scripts", JSONObject().put("controlnet", JSONObject().put("args", JSONArray().put(
                    JSONObject().put("enabled", true).put("model", cnModel).put("weight", (cnWeight.toDoubleOrNull() ?: 1.0)).put("input_image", b64img)
                ))))
            }
        }.toString()
        val req = Request.Builder().url(url).post(payload.toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = JSONObject(body).optJSONArray("images") ?: return emptyList()
            val out = mutableListOf<Uri>()
            for (i in 0 until arr.length()) {
                val b64 = arr.getString(i)
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                savePng(ctx, bytes)?.let { out.add(it) }
            }
            return out
        }
    }

    private fun savePng(ctx: Context, bytes: ByteArray): Uri? {
        val name = "Luna_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/LunaStudio")
            }
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        var out: OutputStream? = null
        return try {
            out = resolver.openOutputStream(uri); out?.write(bytes); out?.flush(); uri
        } catch (_: Throwable) { null } finally { out?.close() }
    }
}
