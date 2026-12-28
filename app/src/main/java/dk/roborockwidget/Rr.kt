package dk.roborockwidget

import android.content.SharedPreferences
import android.util.Base64
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** Uofficiel Roborock-sky-klient (samme protokol som Roborock-appen). */
object Rr {
    private val BASES = listOf(
        "https://usiot.roborock.com", "https://euiot.roborock.com",
        "https://cniot.roborock.com", "https://ruiot.roborock.com"
    )
    private const val SALT = "TXdfu\$jyZ#TZHsg4"
    private const val CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    private fun md5(b: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(b)
    private fun md5hex(s: String): String = md5(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    private fun rnd(n: Int): String = (1..n).map { CHARS[Random.nextInt(CHARS.length)] }.joinToString("")
    private fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun clientId(email: String, dev: String) = b64(md5((email + dev).toByteArray()))

    private fun http(
        method: String, url: String,
        headers: Map<String, String> = emptyMap(),
        form: Map<String, String>? = null
    ): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10000
        c.readTimeout = 15000
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (method == "POST") {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = form?.entries?.joinToString("&") { enc(it.key) + "=" + enc(it.value) } ?: ""
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
        val text = stream.bufferedReader().use { it.readText() }
        c.disconnect()
        return try { JSONObject(text) } catch (e: Exception) { throw Exception("Uventet svar fra Roborock ($code)") }
    }

    private class Info(val base: String, val country: String, val cc: String)

    private fun discover(from: String, email: String): Info? {
        val r = http("POST", "$from/api/v1/getUrlByEmail?email=${enc(email)}&needtwostepauth=false")
        val code = r.optInt("code")
        if (code == 2003) throw Exception("E-mailadressen ser forkert ud")
        if (code != 200) return null
        val d = r.optJSONObject("data") ?: return null
        val country = d.optString("country", "")
        val cc = d.optString("countrycode", "")
        if (country.isEmpty() && cc.isEmpty()) return null
        return Info(d.optString("url"), country, cc)
    }

    private fun deviceId(p: SharedPreferences): String {
        var d = p.getString("dev", null)
        if (d == null) { d = rnd(22); p.edit().putString("dev", d).apply() }
        return d
    }

    /** Trin 1: send engangskode til e-mail. */
    fun sendCode(p: SharedPreferences, email: String) {
        val dev = deviceId(p)
        var lastMsg = "Kunne ikke finde din Roborock-konto"
        for (b in BASES) {
            val info = try { discover(b, email) } catch (e: Exception) { if (e.message?.startsWith("E-mail") == true) throw e else null } ?: continue
            val r = http(
                "POST", "${info.base}/api/v4/email/code/send",
                mapOf("header_clientid" to clientId(email, dev), "header_clientlang" to "en"),
                mapOf("email" to email, "type" to "login", "platform" to "")
            )
            val code = r.optInt("code")
            if (code == 200) {
                p.edit().putString("email", email).putString("base", info.base)
                    .putString("country", info.country).putString("cc", info.cc).apply()
                return
            }
            if (code == 3030) continue
            lastMsg = when (code) {
                2008 -> "Kontoen findes ikke. Tjek e-mailadressen"
                9002 -> "For mange koder bestilt. Prøv igen senere"
                else -> "Fejl ${r.optString("msg")} ($code)"
            }
            throw Exception(lastMsg)
        }
        throw Exception(lastMsg)
    }

    /** Trin 2: log ind med koden, find støvsuger og gem alt. Returnerer støvsugerens navn. */
    fun login(p: SharedPreferences, code: String): String {
        val email = p.getString("email", "") ?: ""
        val base = p.getString("base", "") ?: ""
        val country = p.getString("country", "") ?: ""
        val cc = p.getString("cc", "") ?: ""
        val dev = deviceId(p)
        if (email.isEmpty() || base.isEmpty()) throw Exception("Tryk først SEND KODE")
        val cid = mapOf("header_clientid" to clientId(email, dev))

        var major = 14; var minor = 0
        try {
            val a = http("GET", "$base/api/v3/app/agreement/latest?country=${enc(country)}", mapOf("header_clientlang" to "en"))
            if (a.optInt("code") == 200) {
                val d = a.optJSONObject("data")
                if (d != null && d.has("majorVersion") && d.has("minorVersion")) {
                    major = d.getInt("majorVersion"); minor = d.getInt("minorVersion")
                }
            }
        } catch (_: Exception) {}

        var lr = JSONObject()
        for (attempt in 0..2) {
            val ks = rnd(16)
            val ksr = http("POST", "$base/api/v3/key/sign?s=${enc(ks)}", cid)
            val k = ksr.optJSONObject("data")?.optString("k").orEmpty()
            if (k.isEmpty()) throw Exception("Login-trin 1 fejlede (${ksr.optInt("code")})")
            lr = http(
                "POST", "$base/api/v4/auth/email/login/code",
                cid + mapOf(
                    "x-mercy-ks" to ks, "x-mercy-k" to k, "header_clientlang" to "en",
                    "header_appversion" to "4.54.02", "header_phonesystem" to "iOS",
                    "header_phonemodel" to "iPhone16,1"
                ),
                mapOf(
                    "country" to country, "countryCode" to cc, "email" to email, "code" to code,
                    "majorVersion" to major.toString(), "minorVersion" to minor.toString()
                )
            )
            if (lr.optInt("code") != 2018) break
            Thread.sleep(1500)
        }
        val rc = lr.optInt("code")
        if (rc != 200) throw Exception(
            when (rc) {
                2018 -> "Forkert eller gammel kode. Brug koden fra den nyeste e-mail"
                3009 -> "Åbn Roborock-appen og accepter vilkårene først"
                3006 -> "Vilkårene skal accepteres igen i Roborock-appen"
                3039 -> "Kontoen findes ikke i den valgte region"
                else -> "Login fejlede: ${lr.optString("msg")} ($rc)"
            }
        )
        val data = lr.getJSONObject("data")
        val token = data.getString("token")
        val rriot = data.getJSONObject("rriot")
        val ref = rriot.getJSONObject("r")
        val u = rriot.getString("u"); val s = rriot.getString("s")
        val h = rriot.getString("h"); val kk = rriot.getString("k")
        val api = ref.getString("a").trimEnd('/'); val mqtt = ref.getString("m")

        val hd = http("GET", "$base/api/v1/getHomeDetail", mapOf("Authorization" to token))
        if (hd.optInt("code") != 200) throw Exception("Kunne ikke hente hjem (${hd.optInt("code")})")
        val homeId = hd.getJSONObject("data").get("rrHomeId").toString()

        var result: JSONObject? = null
        for (prefix in listOf("/v3", "/v2", "")) {
            val path = "$prefix/user/homes/$homeId"
            try {
                val r = http("GET", api + path, mapOf("Authorization" to hawk(u, s, h, path)))
                if (r.optBoolean("success")) { result = r.optJSONObject("result"); break }
            } catch (_: Exception) {}
        }
        if (result == null) throw Exception("Kunne ikke hente dine enheder")
        val all = ArrayList<JSONObject>()
        for (key in listOf("devices", "receivedDevices")) {
            val arr = result.optJSONArray(key) ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                o.put("_shared", key == "receivedDevices")
                all.add(o)
            }
        }
        if (all.isEmpty()) throw Exception("Ingen støvsuger fundet på kontoen")
        val arr = JSONArray()
        val names = ArrayList<String>()
        for (d in all) {
            arr.put(JSONObject().put("duid", d.getString("duid")).put("name", d.optString("name", "Roborock"))
                .put("localKey", d.getString("localKey")).put("shared", d.optBoolean("_shared", false)))
            names.add(d.optString("name", "Roborock"))
        }
        val roomNames = JSONObject()
        val ra = result.optJSONArray("rooms") ?: JSONArray()
        for (i in 0 until ra.length()) {
            val o = ra.optJSONObject(i) ?: continue
            roomNames.put(o.opt("id").toString(), o.optString("name", ""))
        }
        p.edit().putString("u", u).putString("s", s).putString("h", h).putString("k", kk)
            .putString("mqtt", mqtt).putString("api", api).putString("devices", arr.toString()).putString("rooms", roomNames.toString()).putString("homeid", homeId).apply()
        try { refreshRoomNames(p, all[0].getString("duid")) } catch (_: Exception) {}
        return names.joinToString(", ")
    }

    /** Alle kendte rumnavne (bruges til at holde et rumnavn samlet på én linje). */
    fun roomNameList(p: SharedPreferences): List<String> {
        return try {
            val o = JSONObject(p.getString("rooms", "{}") ?: "{}")
            val base = o.keys().asSequence().map { o.optString(it, "") }.filter { it.isNotBlank() }.toList()
            val custom = p.all.keys.filter { it.startsWith("mapname_") }.flatMap { k ->
                try { val c = JSONObject(p.getString(k, "{}") ?: "{}"); c.keys().asSequence().map { c.optString(it) }.toList() } catch (_: Exception) { emptyList<String>() }
            }
            (base + custom).filter { it.isNotBlank() }.distinct()
        } catch (_: Exception) { emptyList() }
    }

    /** Flet rumnavne ind i de gemte (id -> navn). Understøtter både "id" og "roomId". */
    private fun mergeRoomNames(p: SharedPreferences, arr: JSONArray): Int {
        val names = try { JSONObject(p.getString("rooms", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        var added = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.opt("id") ?: o.opt("roomId") ?: continue
            val name = o.optString("name", "")
            if (name.isNotBlank()) { names.put(id.toString(), name); added++ }
        }
        p.edit().putString("rooms", names.toString()).apply()
        return added
    }

    /**
     * Hent den aktuelle rumliste fra Roborock-kontoen. Listen i hjemmedata kan være forældet,
     * så nye eller omdøbte rum (fx "Lille stue") findes først her.
     */
    fun refreshRoomNames(p: SharedPreferences, duid: String): Int {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val h = p.getString("h", "") ?: ""
        val api = p.getString("api", "") ?: ""
        if (api.isEmpty()) throw Exception("Log ind igen i appen")
        val shared = devices(p).firstOrNull { it.duid == duid }?.shared == true
        val homeId = p.getString("homeid", "") ?: ""
        val path = if (shared) "/user/deviceshare/query/$duid/rooms" else {
            if (homeId.isEmpty()) throw Exception("Log ind igen én gang for at hente alle rumnavne")
            "/user/homes/$homeId/rooms"
        }
        val r = http("GET", api + path, mapOf("Authorization" to hawk(u, s, h, path)))
        if (!r.optBoolean("success")) throw Exception("Kunne ikke hente rumnavne")
        return mergeRoomNames(p, r.optJSONArray("result") ?: JSONArray())
    }

    private fun Dev0(arr: JSONArray): String? = if (arr.length() > 0) arr.getJSONObject(0).optString("duid") else null

    /** Hent støvsugere og rumnavne igen uden ny kode (kræver, at der er logget ind én gang med denne version). */
    fun refreshHome(p: SharedPreferences): String {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val h = p.getString("h", "") ?: ""
        val api = p.getString("api", "") ?: ""
        val homeId = p.getString("homeid", "") ?: ""
        if (api.isEmpty() || homeId.isEmpty()) throw Exception("Log ind igen én gang (send kode og log ind). Bagefter kan du opdatere her.")
        var result: JSONObject? = null
        for (prefix in listOf("/v3", "/v2", "")) {
            val path = "$prefix/user/homes/$homeId"
            try {
                val r = http("GET", api + path, mapOf("Authorization" to hawk(u, s, h, path)))
                if (r.optBoolean("success")) { result = r.optJSONObject("result"); break }
            } catch (_: Exception) {}
        }
        if (result == null) throw Exception("Kunne ikke hente dine enheder")
        val arr = JSONArray()
        val names = ArrayList<String>()
        for (key in listOf("devices", "receivedDevices")) {
            val a = result.optJSONArray(key) ?: JSONArray()
            for (i in 0 until a.length()) {
                val d = a.getJSONObject(i)
                arr.put(JSONObject().put("duid", d.getString("duid")).put("name", d.optString("name", "Roborock")).put("localKey", d.getString("localKey")).put("shared", key == "receivedDevices"))
                names.add(d.optString("name", "Roborock"))
            }
        }
        val roomNames = JSONObject()
        val ra = result.optJSONArray("rooms") ?: JSONArray()
        for (i in 0 until ra.length()) {
            val o = ra.optJSONObject(i) ?: continue
            roomNames.put(o.opt("id").toString(), o.optString("name", ""))
        }
        p.edit().putString("devices", arr.toString()).putString("rooms", roomNames.toString()).apply()
        var extra = 0
        try {
            val first = Dev0(arr)
            if (first != null) extra = refreshRoomNames(p, first)
        } catch (_: Exception) {}
        val total = try { JSONObject(p.getString("rooms", "{}") ?: "{}").length() } catch (_: Exception) { roomNames.length() }
        return names.joinToString(", ") + " ($total rumnavne hentet)"
    }

    /** Henter listen over støvsugere igen og fortæller, hvad der er tilføjet eller fjernet. */
    fun refreshDevicesReport(p: SharedPreferences): String {
        val before = devices(p).associate { it.duid to it.name }
        refreshHome(p)
        val after = devices(p).associate { it.duid to it.name }
        val added = after.filterKeys { it !in before }.values
        val removed = before.filterKeys { it !in after }.values
        val sb = StringBuilder()
        if (added.isNotEmpty()) sb.append(Lang.tr("Tilføjet")).append(": ").append(added.joinToString(", ")).append("\n")
        if (removed.isNotEmpty()) sb.append(Lang.tr("Fjernet")).append(": ").append(removed.joinToString(", ")).append("\n")
        if (added.isEmpty() && removed.isEmpty()) sb.append(Lang.tr("Ingen ændringer")).append("\n")
        sb.append(Lang.tr("Støvsugere") + ": " + (if (after.isEmpty()) "-" else after.values.joinToString(", ")))
        return sb.toString()
    }

    class Dev(val duid: String, val name: String, val localKey: String, val shared: Boolean = false)

    fun devices(p: SharedPreferences): List<Dev> {
        val out = ArrayList<Dev>()
        try {
            val arr = JSONArray(p.getString("devices", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Dev(o.getString("duid"), o.optString("name", "Roborock"), o.getString("localKey"), o.optBoolean("shared", false)))
            }
        } catch (_: Exception) {}
        return out
    }

    /** Hent rutiner (scener) fra Roborock-appen for en støvsuger. */
    fun scenes(p: SharedPreferences, duid: String): List<Pair<Long, String>> {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val h = p.getString("h", "") ?: ""
        val api = p.getString("api", "") ?: ""
        if (api.isEmpty()) throw Exception("Log ind igen i hovedappen")
        val path = "/user/scene/device/$duid"
        val r = http("GET", api + path, mapOf("Authorization" to hawk(u, s, h, path)))
        if (!r.optBoolean("success")) throw Exception("Kunne ikke hente rutiner")
        val arr = r.optJSONArray("result") ?: JSONArray()
        val out = ArrayList<Pair<Long, String>>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Pair(o.optLong("id"), o.optString("name", "Rutine")))
        }
        return out
    }

    /** Kør en rutine fra Roborock-appen. */
    fun runScene(p: SharedPreferences, id: Long): String {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val h = p.getString("h", "") ?: ""
        val api = p.getString("api", "") ?: ""
        if (api.isEmpty()) return "Åbn appen og log ind igen"
        val path = "/user/scene/$id/execute"
        val r = http("POST", api + path, mapOf("Authorization" to hawk(u, s, h, path)))
        return if (r.optBoolean("success")) "OK" else "Fejl: " + r.optString("msg", "ukendt")
    }

    private fun hawk(u: String, s: String, h: String, path: String): String {
        val ts = System.currentTimeMillis() / 1000
        val nonce = rnd(8)
        val pre = listOf(u, s, nonce, ts.toString(), md5hex(path), "", "").joinToString(":")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(h.toByteArray(), "HmacSHA256"))
        return "Hawk id=\"$u\",s=\"$s\",ts=\"$ts\",nonce=\"$nonce\",mac=\"${b64(mac.doFinal(pre.toByteArray()))}\""
    }

    private fun encodeTs(ts: Long): String {
        val hx = ts.toString(16).padStart(8, '0')
        return listOf(5, 6, 3, 7, 1, 2, 0, 4).map { hx[it] }.joinToString("")
    }

    private fun buildMessage(method: String, params: JSONArray, localKey: String, reqId: Int, extra: JSONObject? = null): ByteArray {
        val ts = System.currentTimeMillis() / 1000
        val seq = Random.nextInt(100000, 1000000)
        val r = Random.nextInt(10000, 100000)
        val inner = JSONObject().put("id", reqId).put("method", method).put("params", params)
        if (extra != null) inner.put("security", extra)
        val payload = JSONObject().put("dps", JSONObject().put("101", inner.toString()))
            .put("t", ts).toString().toByteArray()
        val key = md5((encodeTs(ts) + localKey + SALT).toByteArray())
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val ct = cipher.doFinal(payload)
        val bb = ByteBuffer.allocate(3 + 4 + 4 + 4 + 2 + 2 + ct.size + 4)
        bb.put("1.0".toByteArray())
        bb.putInt(seq); bb.putInt(r); bb.putInt(ts.toInt())
        bb.putShort(101); bb.putShort(ct.size.toShort())
        bb.put(ct)
        val crc = CRC32()
        crc.update(bb.array(), 0, bb.position())
        bb.putInt(crc.value.toInt())
        return bb.array()
    }

    private class Frame(val proto: Int, val seq: Int, val rnd: Int, val ts: Int, val payload: ByteArray)

    /** Afkoder en rå besked (alle protokoller) og dekrypterer nyttelasten. */
    private fun decodeFrame(data: ByteArray, localKey: String): Frame? {
        try {
            if (data.size < 3 + 4 + 4 + 4 + 2 + 2 + 4) return null
            val bb = ByteBuffer.wrap(data)
            bb.position(3)
            val seq = bb.getInt(); val rn = bb.getInt()
            val tsI = bb.getInt()
            val ts = tsI.toLong() and 0xFFFFFFFFL
            val proto = bb.getShort().toInt() and 0xFFFF
            val len = bb.getShort().toInt() and 0xFFFF
            if (len <= 0 || bb.remaining() < len + 4) return null
            val ct = ByteArray(len)
            bb.get(ct)
            val key = md5((encodeTs(ts) + localKey + SALT).toByteArray())
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
            return Frame(proto, seq, rn, tsI, cipher.doFinal(ct))
        } catch (e: Exception) { return null }
    }

    /** Rengør et lille område (kortets egne enheder, mm). */
    fun spotClean(p: SharedPreferences, duid: String, x1: Int, y1: Int, x2: Int, y2: Int, repeat: Int = 1): Boolean {
        val zone = JSONArray().put(minOf(x1, x2)).put(minOf(y1, y2)).put(maxOf(x1, x2)).put(maxOf(y1, y2)).put(repeat)
        val ok = exchange(p, duid, "app_zoned_clean", JSONArray().put(zone), 5) != null
        if (ok) EventLog.add(p, "📱", "Punktrengøring startet fra kortet")
        return ok
    }

    /** Henter kortet fra støvsugeren (kan komme i flere dele). */
    @Volatile var lastRaw: ByteArray? = null

    fun fetchMap(p: SharedPreferences, duid: String, waitSec: Long = 14): RrMap? {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val k = p.getString("k", "") ?: ""
        val mqtt = p.getString("mqtt", "") ?: ""
        val local = devices(p).firstOrNull { it.duid == duid }?.localKey ?: ""
        if (u.isEmpty() || duid.isEmpty() || local.isEmpty()) throw Exception("Åbn appen og log ind igen")
        val uri = URI(mqtt)
        val server = (if (uri.scheme == "ssl" || uri.scheme == "mqtts") "ssl" else "tcp") + "://" + uri.host + ":" + uri.port
        val user = md5hex("$u:$k").substring(2, 10)
        val pass = md5hex("$s:$k").substring(16)
        val inTopic = "rr/m/i/$u/$user/$duid"
        val outTopic = "rr/m/o/$u/$user/$duid"
        val endpoint = b64(md5(k.toByteArray()).copyOfRange(8, 14))
        val nonce = ByteArray(16).also { Random.nextBytes(it) }
        val nonceHex = nonce.joinToString("") { "%02x".format(it) }
        val endpointBytes = endpoint.toByteArray()
        val parts = ConcurrentHashMap<Long, java.util.TreeMap<Int, Pair<Boolean, ByteArray>>>()
        val result = AtomicReference<ByteArray?>(null)
        val latch = CountDownLatch(1)

        fun tryDecode(payload: ByteArray): ByteArray? {
            if (payload.size < 24) return null
            for (i in endpointBytes.indices) if (payload[i] != endpointBytes[i]) return null
            val body = payload.copyOfRange(24, payload.size)
            val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(nonce, "AES"), javax.crypto.spec.IvParameterSpec(ByteArray(16)))
            val dec = c.doFinal(body)
            return java.util.zip.GZIPInputStream(dec.inputStream()).readBytes()
        }

        val client = MqttClient(server, rnd(16), MemoryPersistence())
        try {
            val o = MqttConnectOptions()
            o.userName = user
            o.password = pass.toCharArray()
            o.isCleanSession = true
            o.connectionTimeout = 10
            o.keepAliveInterval = 30
            o.mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
            client.setCallback(object : MqttCallback {
                override fun connectionLost(cause: Throwable?) {}
                override fun messageArrived(topic: String?, message: MqttMessage?) {
                    try {
                        val f = message?.payload?.let { decodeFrame(it, local) } ?: return
                        if (f.proto != 300 && f.proto != 301) return
                        val key = (f.rnd.toLong() shl 32) xor (f.ts.toLong() and 0xFFFFFFFFL)
                        val m = parts.getOrPut(key) { java.util.TreeMap() }
                        synchronized(m) {
                            m[f.seq] = Pair(f.proto == 301, f.payload)
                            val last = m.lastEntry()
                            if (last.value.first) {
                                val seqs = m.keys.toList()
                                val contiguous = seqs.zipWithNext().all { it.second == it.first + 1 }
                                if (contiguous) {
                                    val all = java.io.ByteArrayOutputStream()
                                    for (v in m.values) all.write(v.second)
                                    val d = tryDecode(all.toByteArray())
                                    if (d != null) { result.set(d); latch.countDown() }
                                }
                            }
                        }
                    } catch (_: Throwable) {}
                }
                override fun deliveryComplete(token: IMqttDeliveryToken?) {}
            })
            client.connect(o)
            client.subscribe(outTopic, 1)
            val reqId = Random.nextInt(10000, 32768)
            val sec = JSONObject().put("endpoint", endpoint).put("nonce", nonceHex)
            val m = MqttMessage(buildMessage("get_map_v1", JSONArray(), local, reqId, sec))
            m.qos = 1
            client.publish(inTopic, m)
            latch.await(waitSec, TimeUnit.SECONDS)
            val raw = result.get() ?: return null
            lastRaw = raw
            return RrMap.parse(raw)
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    /** Afkoder et svar (protokol 102) fra støvsugeren. Returnerer det indre JSON-svar eller null. */
    private fun decodeResponse(data: ByteArray, localKey: String): JSONObject? {
        try {
            if (data.size < 3 + 4 + 4 + 4 + 2 + 2 + 4) return null
            val bb = ByteBuffer.wrap(data)
            bb.position(3)
            bb.getInt(); bb.getInt()
            val ts = bb.getInt().toLong() and 0xFFFFFFFFL
            val proto = bb.getShort().toInt() and 0xFFFF
            if (proto != 102) return null
            val len = bb.getShort().toInt() and 0xFFFF
            if (len <= 0 || bb.remaining() < len + 4) return null
            val ct = ByteArray(len)
            bb.get(ct)
            val key = md5((encodeTs(ts) + localKey + SALT).toByteArray())
            val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
            val j = JSONObject(String(cipher.doFinal(ct)))
            val s = j.optJSONObject("dps")?.optString("102", "") ?: ""
            return if (s.isEmpty()) null else JSONObject(s)
        } catch (e: Exception) {
            return null
        }
    }

    private val STATES = mapOf(
        1 to "Starter", 2 to "Taget af laderen", 3 to "Venter", 4 to "Fjernstyret", 5 to "Rengør",
        6 to "Kører hjem", 7 to "Manuel tilstand", 8 to "Lader", 9 to "Opladningsfejl", 10 to "På pause",
        11 to "Punktrengøring", 12 to "Fejl", 13 to "Lukker ned", 14 to "Opdaterer", 15 to "Dokker",
        16 to "Kører til punkt", 17 to "Zonerengøring", 18 to "Områderengøring", 22 to "Tømmer støvbeholder",
        23 to "Vasker mop", 26 to "Kører til mopvask", 100 to "Fuldt opladet"
    )

    private fun describe(method: String, inner: JSONObject): String {
        val err = inner.optJSONObject("error")
        if (err != null) return "Fejl: " + err.optString("message", err.toString()).take(60)
        val res = inner.optJSONArray("result")
        if (method == "get_status") {
            val o = res?.optJSONObject(0) ?: return "Ingen status"
            val st = STATES[o.optInt("state", -1)] ?: "ukendt tilstand"
            val bat = if (o.has("battery")) ", batteri " + o.optInt("battery") + "%" else ""
            val e = o.optInt("error_code", 0)
            return st + bat + if (e != 0) ", fejlkode $e" else ""
        }
        return if (res != null && res.optString(0) == "ok") "OK" else "Svar: " + (res?.toString() ?: "?").take(60)
    }

    /** Send en eller flere kommandoer på samme forbindelse og vent på svar til hver. */
    private fun exchangeSteps(p: SharedPreferences, duid: String, steps: List<Pair<String, JSONArray>>, waitSec: Long): List<JSONObject?> {
        val u = p.getString("u", "") ?: ""
        val s = p.getString("s", "") ?: ""
        val k = p.getString("k", "") ?: ""
        val mqtt = p.getString("mqtt", "") ?: ""
        val local = devices(p).firstOrNull { it.duid == duid }?.localKey ?: ""
        if (u.isEmpty() || duid.isEmpty() || local.isEmpty()) throw Exception("Åbn appen og log ind igen")
        val uri = URI(mqtt)
        val server = (if (uri.scheme == "ssl" || uri.scheme == "mqtts") "ssl" else "tcp") + "://" + uri.host + ":" + uri.port
        val user = md5hex("$u:$k").substring(2, 10)
        val pass = md5hex("$s:$k").substring(16)
        val inTopic = "rr/m/i/$u/$user/$duid"
        val outTopic = "rr/m/o/$u/$user/$duid"
        val replies = ConcurrentHashMap<Int, JSONObject>()
        val latches = ConcurrentHashMap<Int, CountDownLatch>()

        val client = MqttClient(server, rnd(16), MemoryPersistence())
        try {
            val o = MqttConnectOptions()
            o.userName = user
            o.password = pass.toCharArray()
            o.isCleanSession = true
            o.connectionTimeout = 10
            o.keepAliveInterval = 30
            o.mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
            client.setCallback(object : MqttCallback {
                override fun connectionLost(cause: Throwable?) {}
                override fun messageArrived(topic: String?, message: MqttMessage?) {
                    val j = message?.payload?.let { decodeResponse(it, local) } ?: return
                    val id = j.optInt("id")
                    val l = latches[id] ?: return
                    replies[id] = j
                    l.countDown()
                }
                override fun deliveryComplete(token: IMqttDeliveryToken?) {}
            })
            client.connect(o)
            client.subscribe(outTopic, 1)
            val out = ArrayList<JSONObject?>()
            for ((method, params) in steps) {
                val reqId = Random.nextInt(10000, 32768)
                val latch = CountDownLatch(1)
                latches[reqId] = latch
                val m = MqttMessage(buildMessage(method, params, local, reqId))
                m.qos = 1
                client.publish(inTopic, m)
                latch.await(waitSec, TimeUnit.SECONDS)
                out.add(replies[reqId])
            }
            return out
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun exchange(p: SharedPreferences, duid: String, method: String, params: JSONArray, waitSec: Long): JSONObject? =
        exchangeSteps(p, duid, listOf(Pair(method, params)), waitSec)[0]

    /** Send en kommando (fx app_start eller set_custom_mode|[103]) til støvsugeren via Roborocks sky. */
    /** Navnet på støvsugeren, men kun hvis der er flere (bruges i loggen). */
    fun devName(p: SharedPreferences, duid: String): String? {
        val l = devices(p)
        return if (l.size > 1) l.firstOrNull { it.duid == duid }?.name else null
    }

    fun command(p: SharedPreferences, duid: String, spec: String): String {
        if (spec.startsWith("timers_")) return timersAction(p, duid, spec.removePrefix("timers_"))
        if (spec == "cycle_fan") return cycle(p, duid, true)
        if (spec == "cycle_water") return cycle(p, duid, false)
        val method = spec.substringBefore('|')
        val params = if (spec.contains('|')) JSONArray(spec.substringAfter('|')) else JSONArray()
        val r = exchange(p, duid, method, params, 5)
        if (r != null) {
            val nm = mapOf("app_start" to "Start", "app_pause" to "Pause", "app_stop" to "Stop", "app_charge" to "Sendt hjem", "find_me" to "Find støvsuger")[method]
            if (nm != null) EventLog.add(p, "📱", "Sendt fra telefonen: $nm", devName(p, duid))
        }
        return if (r != null) describe(method, r) else "Sendt (intet svar)"
    }

    /** Hent støvsugerens rum: (rum-nummer på kortet, navn). */
    /** Egne navne på rum (rumnummer på kortet -> navn). */
    fun customNames(p: SharedPreferences, duid: String): Map<Int, String> = try {
        val o = JSONObject(p.getString("mapname_$duid", "{}") ?: "{}")
        o.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to o.optString(k) } }.filter { it.second.isNotBlank() }.toMap()
    } catch (_: Exception) { emptyMap() }

    fun setCustomName(p: SharedPreferences, duid: String, seg: Int, name: String?) {
        val o = try { JSONObject(p.getString("mapname_$duid", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        if (name.isNullOrBlank()) o.remove(seg.toString()) else o.put(seg.toString(), name.trim())
        val e = p.edit().putString("mapname_$duid", o.toString())
        try {
            val sg = JSONObject(p.getString("seg_$duid", "{}") ?: "{}")
            if (!name.isNullOrBlank()) sg.put(seg.toString(), name.trim())
            else sg.remove(seg.toString())
            e.putString("seg_$duid", sg.toString())
        } catch (_: Exception) {}
        e.apply()
    }

    fun rooms(p: SharedPreferences, duid: String): List<Pair<Int, String>> {
        val r = exchange(p, duid, "get_room_mapping", JSONArray(), 8) ?: throw Exception("Intet svar fra støvsugeren")
        val res = r.optJSONArray("result") ?: JSONArray()
        fun names(): JSONObject = try { JSONObject(p.getString("rooms", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        var known = names()
        // Mangler der navne til nogle af rummene, hentes den aktuelle rumliste fra kontoen
        var missing = false
        for (i in 0 until res.length()) {
            val e = res.optJSONArray(i) ?: continue
            if (known.optString(e.opt(1)?.toString() ?: "", "").isEmpty()) missing = true
        }
        if (missing) {
            try { refreshRoomNames(p, duid); known = names() } catch (_: Exception) {}
        }
        val out = ArrayList<Pair<Int, String>>()
        for (i in 0 until res.length()) {
            val e = res.optJSONArray(i) ?: continue
            val seg = e.optInt(0, -1)
            if (seg < 0) continue
            val name = customNames(p, duid)[seg] ?: known.optString(e.opt(1)?.toString() ?: "", "").ifEmpty { "Rum $seg" }
            out.add(Pair(seg, name))
        }
        try {
            val jo = JSONObject(); out.forEach { jo.put(it.first.toString(), it.second) }
            p.edit().putString("seg_$duid", jo.toString()).apply()
        } catch (_: Exception) {}
        return out
    }

    private fun segmentParams(ids: List<Int>, times: Int): JSONArray =
        if (times <= 1) JSONArray(ids)
        else JSONArray().put(JSONObject().put("segments", JSONArray(ids)).put("repeat", times))

    /** Indstil sugestyrke og vandmængde (hvis angivet) og start rengøring af rummene. */
    fun cleanRooms(p: SharedPreferences, duid: String, ids: List<Int>, times: Int, fan: Int, water: Int): String {
        val steps = ArrayList<Pair<String, JSONArray>>()
        if (fan > 0) steps.add(Pair("set_custom_mode", JSONArray().put(fan)))
        if (water > 0) steps.add(Pair("set_water_box_custom_mode", JSONArray().put(water)))
        steps.add(Pair("app_segment_clean", segmentParams(ids, times)))
        val r = exchangeSteps(p, duid, steps, 5)
        val last = r.last() ?: return "Sendt (intet svar)"
        EventLog.add(p, "📱", "Rumrengøring startet fra telefonen: " + EventLog.segNames(p, duid, ids) + (if (times > 1) " ($times gange)" else ""), devName(p, duid))
        return describe("app_segment_clean", last)
    }

    /** Støvsugerens tilstand som tal (5 = rengør, 8 = lader, 12 = fejl osv.), eller -1. */
    fun statusState(p: SharedPreferences, duid: String): Int {
        val st = exchange(p, duid, "get_status", JSONArray(), 6)?.optJSONArray("result")?.optJSONObject(0)
        return st?.optInt("state", -1) ?: -1
    }

    private val FAN_LEVELS = listOf(101, 102, 103, 104)
    private val FAN_NAMES = listOf("Stille", "Balanceret", "Turbo", "Max")
    private val WATER_LEVELS = listOf(200, 201, 202, 203)
    private val WATER_NAMES = listOf("Fra", "Lav", "Mellem", "Høj")

    /** Skift sugestyrke eller vandmængde ét trin og vis niveauet med bjælker. */
    fun cycle(p: SharedPreferences, duid: String, fan: Boolean): String {
        val st = exchange(p, duid, "get_status", JSONArray(), 6)?.optJSONArray("result")?.optJSONObject(0)
            ?: throw Exception("Kunne ikke læse status")
        val levels = if (fan) FAN_LEVELS else WATER_LEVELS
        val cur = st.optInt(if (fan) "fan_power" else "water_box_mode", -1)
        val next = (levels.indexOf(cur) + 1) % levels.size
        val r = exchange(p, duid, if (fan) "set_custom_mode" else "set_water_box_custom_mode", JSONArray().put(levels[next]), 5)
        val ok = r != null && describe("x", r) == "OK"
        val total = if (fan) 4 else 3
        val filled = if (fan) next + 1 else next
        val bars = "■".repeat(filled) + "□".repeat(total - filled)
        val name = (if (fan) FAN_NAMES else WATER_NAMES)[next]
        return (if (fan) "Sugestyrke" else "Vandmængde") + ": " + bars + "\n" + name + " ($filled af $total)" +
            if (ok) "" else "\n(intet svar fra støvsugeren)"
    }

    // ---------- tidsplaner ----------
    class Timer(val id: String, val on: Boolean, val cron: String, val action: JSONArray? = null)
    class St(val state: Int, val battery: Int, val error: Int, val cleanSec: Int = 0, val cleanM2: Int = 0,
             val waterShort: Int = 0, val waterBox: Int = -1, val waterMode: Int = 0)

    fun statusInfo(p: SharedPreferences, duid: String): St? {
        val o = exchange(p, duid, "get_status", JSONArray(), 6)?.optJSONArray("result")?.optJSONObject(0) ?: return null
        return St(o.optInt("state", -1), o.optInt("battery", -1), o.optInt("error_code", 0), o.optInt("clean_time", 0), (o.optLong("clean_area", 0L) / 1000000L).toInt(),
            o.optInt("water_shortage_status", 0), o.optInt("water_box_status", -1), o.optInt("water_box_mode", 0))
    }

    fun getTimers(p: SharedPreferences, duid: String): List<Timer> {
        val r = exchange(p, duid, "get_timer", JSONArray(), 6) ?: throw Exception("Intet svar fra støvsugeren")
        var res = r.optJSONArray("result") ?: JSONArray()
        if (res.length() == 1 && res.optJSONArray(0)?.optJSONArray(0) != null) res = res.optJSONArray(0)!!
        val out = ArrayList<Timer>()
        for (i in 0 until res.length()) {
            val e = res.optJSONArray(i) ?: continue
            val id = e.opt(0)?.toString() ?: continue
            out.add(Timer(id, e.opt(1)?.toString() == "on", e.optJSONArray(2)?.optString(0) ?: "", e.optJSONArray(2)?.optJSONArray(1)))
        }
        return out
    }

    private fun cronField(f: String, min: Int, max: Int): Set<Int>? {
        val out = HashSet<Int>()
        for (part in f.split(",")) {
            if (part == "*") { for (i in min..max) out.add(i); continue }
            val r = part.split("-")
            if (r.size == 2) {
                val a = r[0].toIntOrNull() ?: return null
                val b = r[1].toIntOrNull() ?: return null
                for (i in a..b) out.add(i)
            } else out.add(part.toIntOrNull() ?: return null)
        }
        return out
    }

    /** Tidspunkt for næste kørsel (millisekunder) ud fra aktive tidsplaner, eller null. */
    fun nextRun(crons: List<String>, now: Long = System.currentTimeMillis()): Long? {
        var best: Long? = null
        for (c in crons) {
            val f = c.trim().split(Regex("\\s+"))
            if (f.size < 5) continue
            val mins = cronField(f[0], 0, 59) ?: continue
            val hours = cronField(f[1], 0, 23) ?: continue
            val dows = (cronField(f[4], 0, 7) ?: continue).map { it % 7 }.toSet()
            for (off in 0..7) {
                val day = java.util.Calendar.getInstance().apply { timeInMillis = now; add(java.util.Calendar.DAY_OF_YEAR, off) }
                if ((day.get(java.util.Calendar.DAY_OF_WEEK) - 1) !in dows) continue
                for (h in hours.sorted()) for (m in mins.sorted()) {
                    val t = (day.clone() as java.util.Calendar).apply {
                        set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m)
                        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    if (t > now && (best == null || t < best!!)) best = t
                }
            }
        }
        return best
    }

    /** Fx "i dag 17:00", "i morgen 09:00" eller "lør 11:30". */
    fun nextRunText(t: Long, now: Long = System.currentTimeMillis()): String {
        val a = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val b = java.util.Calendar.getInstance().apply { timeInMillis = t }
        val hm = String.format("%02d:%02d", b.get(java.util.Calendar.HOUR_OF_DAY), b.get(java.util.Calendar.MINUTE))
        val dayDiff = ((b.get(java.util.Calendar.YEAR) - a.get(java.util.Calendar.YEAR)) * 366 + b.get(java.util.Calendar.DAY_OF_YEAR) - a.get(java.util.Calendar.DAY_OF_YEAR))
        val names = when (Lang.code) {
            "en" -> listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            "de" -> listOf("So", "Mo", "Di", "Mi", "Do", "Fr", "Sa")
            else -> listOf("søn", "man", "tirs", "ons", "tors", "fre", "lør")
        }
        return when {
            dayDiff <= 0 -> Lang.tr("i dag") + " " + hm
            dayDiff == 1 -> Lang.tr("i morgen") + " " + hm
            else -> names[b.get(java.util.Calendar.DAY_OF_WEEK) - 1] + " " + hm
        }
    }

    fun cronText(cron: String): String {
        val f = cron.trim().split(Regex("\\s+"))
        if (f.size < 5) return cron
        val m = f[0].toIntOrNull()
        val h = f[1].toIntOrNull()
        val time = if (m != null && h != null) String.format("%02d:%02d", h, m) else cron
        val names = when (Lang.code) {
            "en" -> listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            "de" -> listOf("So", "Mo", "Di", "Mi", "Do", "Fr", "Sa")
            else -> listOf("søn", "man", "tirs", "ons", "tors", "fre", "lør")
        }
        val daily = when (Lang.code) { "en" -> "every day"; "de" -> "täglich"; else -> "hver dag" }
        val days = f[4]
        val txt = if (days == "*") daily else {
            val nums = days.split(",").mapNotNull { it.toIntOrNull() }.map { if (it == 7) 0 else it }.distinct().sorted()
            when {
                nums == listOf(1, 2, 3, 4, 5) -> names[1] + "–" + names[5]
                nums == listOf(0, 6) -> names[6] + "–" + names[0]
                nums.isEmpty() -> days
                else -> nums.joinToString(", ") { names[it % 7] }
            }
        }
        return "$time $txt"
    }

    fun setTimerOn(p: SharedPreferences, duid: String, id: String, on: Boolean): Boolean =
        exchange(p, duid, "upd_timer", JSONArray().put(id).put(if (on) "on" else "off"), 5) != null

    fun deleteTimer(p: SharedPreferences, duid: String, id: String): Boolean =
        exchange(p, duid, "del_timer", JSONArray().put(id), 5) != null

    /** Ny tidsplan. action kopieres fra en eksisterende plan, ellers hele huset. */
    fun addTimer(p: SharedPreferences, duid: String, cron: String, action: JSONArray?, on: Boolean): Boolean {
        val id = System.currentTimeMillis().toString()
        val act = action ?: JSONArray().put("start_clean").put("")
        val params = JSONArray().put(JSONArray().put(id).put(JSONArray().put(cron).put(act)))
        val r = exchange(p, duid, "set_timer", params, 5) ?: return false
        if (!on) setTimerOn(p, duid, id, false)
        return true
    }

    fun savePlan(p: SharedPreferences, duid: String, on: Int, total: Int, onCrons: List<String>) {
        p.edit().putString("plan_$duid", "$on,$total").putString("plancron_$duid", onCrons.joinToString("|")).apply()
    }

    /** Gemmer hvor mange tidsplaner der er slået til, til statuslinjen. */
    fun refreshPlanSummary(p: SharedPreferences, duid: String) {
        try {
            val l = getTimers(p, duid)
            p.edit().putString("plan_$duid", "${l.count { it.on }},${l.size}")
                .putString("plancron_$duid", l.filter { it.on }.joinToString("|") { it.cron }).apply()
        } catch (_: Exception) {}
    }

    /** Støvsugerens egne tidsplaner: list, on, off eller toggle. */
    fun timersAction(p: SharedPreferences, duid: String, mode: String): String {
        val list = getTimers(p, duid)
        if (list.isEmpty()) return "Ingen tidsplaner fundet"
        if (mode == "list") {
            savePlan(p, duid, list.count { it.on }, list.size, list.filter { it.on }.map { it.cron })
            return "Tidsplaner\n" + list.joinToString("\n") { (if (it.on) "● " else "○ ") + cronText(it.cron) }
        }
        val target = when (mode) { "on" -> true; "off" -> false; else -> !list.any { it.on } }
        val st = if (target) "on" else "off"
        val r = exchangeSteps(p, duid, list.map { Pair("upd_timer", JSONArray().put(it.id).put(st)) }, 5)
        val ok = r.all { it != null }
        if (ok) savePlan(p, duid, if (target) list.size else 0, list.size, if (target) list.map { it.cron } else emptyList())
        else refreshPlanSummary(p, duid)
        return (if (target) "Tidsplaner slået til" else "Tidsplaner slået fra") + "\n" + list.size + (if (list.size == 1) " plan" else " planer") +
            if (ok) "" else "\n(intet svar fra støvsugeren)"
    }
}
