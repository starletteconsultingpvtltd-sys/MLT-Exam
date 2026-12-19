package com.starlette.mltexam

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Purple = Color(0xFF6545D5)
private val Ink = Color(0xFF211B35)
private val Muted = Color(0xFF77718B)
private val Canvas = Color(0xFFF7F5FC)
private val client = OkHttpClient()
private val jsonType = "application/json; charset=utf-8".toMediaType()

@Composable
private fun LinkedProfilePhoto(modifier: Modifier = Modifier) {
    var photo by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        photo = withContext(Dispatchers.IO) {
            val photoUrls = listOf(
                "https://res.cloudinary.com/dtz0urit6/image/upload/q_auto:best,f_jpg/cloudinary-tools-uploads/tx1wgcibdzkv2yfoquj0",
                "https://res.cloudinary.com/zhkvtifb/image/upload/f_auto,q_auto/1000009228",
                "https://i.supaimg.com/2f3bf7f4-9bd6-472f-8f3a-aee640b988bf/d0c6a1fa-6e8a-476e-8f2d-3a32c794ae36.jpg"
            )
            var loaded: androidx.compose.ui.graphics.ImageBitmap? = null
            for (photoUrl in photoUrls) {
                try {
                    val request = Request.Builder().url(photoUrl)
                        .header("User-Agent", "MLT-Exam-Android")
                        .get().build()
                    val candidate = client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) null
                        else response.body?.bytes()?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { original ->
                                // Center-crop to a square, then trim the edges slightly for a closer portrait.
                                val side = minOf(original.width, original.height)
                                val left = (original.width - side) / 2
                                val top = (original.height - side) / 2
                                val square = android.graphics.Bitmap.createBitmap(original, left, top, side, side)
                                val inset = (side * 0.09f).toInt()
                                val closeCrop = android.graphics.Bitmap.createBitmap(
                                    square, inset, inset, side - inset * 2, side - inset * 2
                                )
                                closeCrop.asImageBitmap()
                            }
                        }
                    }
                    if (candidate != null) {
                        loaded = candidate
                        break
                    }
                } catch (_: Exception) { }
            }
            loaded
        }
    }
    if (photo != null) {
        Image(bitmap = photo!!, contentDescription = "Profile photo",
            modifier = modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Surface(modifier = modifier, shape = CircleShape, color = Color(0xFFE9E1FF)) {
            Box(contentAlignment = Alignment.Center) {
                Text("⭐", fontSize = 28.sp)
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MltExamApp(applicationContext) }
    }
}

private object SecureSession {
    private const val alias = "mlt_exam_aes_key"
    private const val file = "mlt_secure_session"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }

    fun save(context: Context, json: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(json.toString().toByteArray())
        context.getSharedPreferences(file, 0).edit()
            .putString("session", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    fun load(context: Context): JSONObject? = try {
        val value = context.getSharedPreferences(file, 0).getString("session", null) ?: return null
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size))))
    } catch (_: Exception) { clear(context); null }

    fun clear(context: Context) {
        context.getSharedPreferences(file, 0).edit().clear().apply()
    }

    fun saveActive(context: Context, json: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = cipher.iv + cipher.doFinal(json.toString().toByteArray())
        context.getSharedPreferences("mlt_active_exam", 0).edit()
            .putString("active", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }

    fun loadActive(context: Context): JSONObject? = try {
        val value = context.getSharedPreferences("mlt_active_exam", 0).getString("active", null) ?: return null
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size))))
    } catch (_: Exception) { clearActive(context); null }

    fun clearActive(context: Context) {
        context.getSharedPreferences("mlt_active_exam", 0).edit().clear().apply()
    }
}

private object AuthApi {
    private val base get() = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey get() = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    private suspend fun post(path: String, data: JSONObject, token: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            check(base.startsWith("https://") && apiKey.isNotBlank()) {
                "Supabase config missing. Check GitHub Actions secrets."
            }
            val builder = Request.Builder().url(base + path)
                .header("apikey", apiKey).header("Content-Type", "application/json")
                .post(data.toString().toRequestBody(jsonType))
            if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer " + token)
            client.newCall(builder.build()).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val detail = try {
                        val obj = JSONObject(raw)
                        obj.optString("msg").ifBlank { obj.optString("message") }
                            .ifBlank { obj.optString("error_description") }
                    } catch (_: Exception) { "" }
                    throw IllegalStateException(detail.ifBlank { "Request failed (" + res.code + ")." })
                }
                if (raw.isBlank()) JSONObject() else if (raw.trim().startsWith("{")) JSONObject(raw) else JSONObject().put("_raw", raw.trim().removeSurrounding("\""))
            }
        }

    suspend fun signup(name: String, email: String, password: String, context: Context): Boolean {
        val result = post("/auth/v1/signup", JSONObject()
            .put("email", email.trim()).put("password", password)
            .put("data", JSONObject().put("full_name", name.trim())))
        val access = result.optString("access_token")
        if (access.isBlank()) return false
        SecureSession.save(context, JSONObject()
            .put("access_token", access)
            .put("refresh_token", result.optString("refresh_token"))
            .put("email", email.trim()))
        return true
    }

    suspend fun login(email: String, password: String, context: Context): String {
        val result = post("/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password))
        val access = result.optString("access_token")
        check(access.isNotBlank()) { "Email verification may be required. Check your inbox." }
        SecureSession.save(context, JSONObject()
            .put("access_token", access).put("refresh_token", result.optString("refresh_token"))
            .put("email", result.optJSONObject("user")?.optString("email") ?: email.trim()))
        return access
    }

    suspend fun restore(context: Context): Pair<String, String>? {
        val old = SecureSession.load(context) ?: return null
        val refresh = old.optString("refresh_token")
        if (refresh.isBlank()) { SecureSession.clear(context); return null }
        return try {
            val result = post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh))
            val access = result.optString("access_token")
            check(access.isNotBlank())
            val email = result.optJSONObject("user")?.optString("email") ?: old.optString("email")
            SecureSession.save(context, JSONObject().put("access_token", access)
                .put("refresh_token", result.optString("refresh_token", refresh)).put("email", email))
            access to email
        } catch (_: Exception) { SecureSession.clear(context); null }
    }

    suspend fun role(token: String): String {
        val result = post("/rest/v1/rpc/current_user_role", JSONObject(), token)
        val value = result.optString("_raw").ifBlank { result.toString().trim('"') }
        return if (value == "admin") "admin" else "student"
    }

    suspend fun profileName(token: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(base + "/auth/v1/user").header("apikey", apiKey)
            .header("Authorization", "Bearer " + token).get().build()
        val user = client.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Could not load profile (" + res.code + ").")
            JSONObject(raw)
        }
        val metaName = user.optJSONObject("user_metadata")?.optString("full_name").orEmpty()
        if (metaName.isNotBlank()) return@withContext metaName
        val id = user.optString("id")
        if (id.isBlank()) return@withContext ""
        val profileReq = Request.Builder().url(base + "/rest/v1/profiles?select=full_name&id=eq.$id")
            .header("apikey", apiKey).header("Authorization", "Bearer " + token).get().build()
        client.newCall(profileReq).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) "" else org.json.JSONArray(raw).optJSONObject(0)?.optString("full_name").orEmpty()
        }
    }

    suspend fun getSubjects(token: String): org.json.JSONArray =
        getArray("/rest/v1/subjects?select=id,name,description,is_published&order=name.asc", token)

    suspend fun addSubject(token: String, name: String, description: String, published: Boolean) {
        post("/rest/v1/subjects", JSONObject().put("name", name.trim())
            .put("description", description.trim()).put("is_published", published), token)
    }

    private suspend fun patchRow(path: String, token: String, data: JSONObject) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(base + path).header("apikey", apiKey)
            .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
            .header("Prefer", "return=minimal").patch(data.toString().toRequestBody(jsonType)).build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Update failed (" + res.code + "): " + raw.take(220))
        }
    }

    private suspend fun deleteRow(path: String, token: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(base + path).header("apikey", apiKey)
            .header("Authorization", "Bearer " + token).delete().build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Delete failed (" + res.code + "): " + raw.take(220))
        }
    }

    suspend fun updateSubject(token: String, id: String, name: String, description: String, published: Boolean) =
        patchRow("/rest/v1/subjects?id=eq.$id", token, JSONObject().put("name", name.trim())
            .put("description", description.trim()).put("is_published", published))
    suspend fun deleteSubject(token: String, id: String) = deleteRow("/rest/v1/subjects?id=eq.$id", token)

    suspend fun updateQuestion(token: String, id: String, subject: String, topic: String, question: String, published: Boolean) =
        patchRow("/rest/v1/questions?id=eq.$id", token, JSONObject().put("subject", subject.trim())
            .put("topic", topic.trim()).put("question_text", question.trim()).put("is_published", published))
    suspend fun deleteQuestion(token: String, id: String) = deleteRow("/rest/v1/questions?id=eq.$id", token)
    suspend fun adminQuestionsFull(token: String) =
        getArray("/rest/v1/questions?select=id,subject,topic,question_text,is_published&order=created_at.desc", token)

    suspend fun adminExams(token: String) =
        getArray("/rest/v1/exams?select=id,title,subject,duration_minutes,marks_per_question,negative_marks,is_published,created_at&order=created_at.desc", token)
    suspend fun updateExam(token: String, id: String, title: String, subject: String, duration: Int, marks: Double, negative: Double, published: Boolean) =
        patchRow("/rest/v1/exams?id=eq.$id", token, JSONObject().put("title", title.trim())
            .put("subject", subject.trim()).put("duration_minutes", duration).put("marks_per_question", marks)
            .put("negative_marks", negative).put("is_published", published))
    suspend fun deleteExam(token: String, id: String) = deleteRow("/rest/v1/exams?id=eq.$id", token)

    suspend fun recover(email: String) {
        post("/auth/v1/recover", JSONObject().put("email", email.trim()))
    }


    suspend fun getQuestions(token: String): org.json.JSONArray = withContext(Dispatchers.IO) {
        check(base.startsWith("https://") && apiKey.isNotBlank()) { "Supabase config missing." }
        val request = Request.Builder()
            .url(base + "/rest/v1/questions?select=id,subject,topic,question_text,options,difficulty&is_published=eq.true&order=created_at.desc")
            .header("apikey", apiKey)
            .header("Authorization", "Bearer " + token)
            .header("Accept", "application/json")
            .get().build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Could not load questions (" + res.code + "). " + raw.take(180))
            org.json.JSONArray(raw)
        }
    }

    suspend fun checkPracticeAnswer(token: String, questionId: String, selectedOption: Int): JSONObject =
        post("/rest/v1/rpc/check_practice_answer",
            JSONObject().put("p_question_id", questionId).put("p_selected_option", selectedOption), token)

    suspend fun importQuestions(token: String, rows: org.json.JSONArray): Int {
        insertRows("/rest/v1/questions", rows, token, returnRepresentation = false)
        return rows.length()
    }

    suspend fun addQuestion(token: String, subject: String, topic: String, question: String,
        options: List<String>, correct: Int, explanation: String, difficulty: String, published: Boolean) {
        val payload = JSONObject()
            .put("subject", subject.trim())
            .put("topic", topic.trim())
            .put("question_text", question.trim())
            .put("options", org.json.JSONArray(options))
            .put("correct_option", correct)
            .put("explanation", explanation.trim())
            .put("difficulty", normalizeQuestionDifficulty(difficulty))
            .put("is_published", published)
        post("/rest/v1/questions", payload, token)
    }


    private suspend fun getArray(path: String, token: String): org.json.JSONArray = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(base + path).header("apikey", apiKey)
            .header("Authorization", "Bearer " + token).get().build()
        client.newCall(request).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Request failed (" + res.code + "): " + raw.take(180))
            org.json.JSONArray(raw)
        }
    }

    private suspend fun insertRows(path: String, payload: org.json.JSONArray, token: String, returnRepresentation: Boolean = true): org.json.JSONArray =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(base + path).header("apikey", apiKey)
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                 .header("Prefer", if (returnRepresentation) "return=representation" else "return=minimal")
                .post(payload.toString().toRequestBody(jsonType)).build()
            client.newCall(request).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) throw IllegalStateException("Save failed (" + res.code + "): " + raw.take(220))
                org.json.JSONArray(raw)
            }
        }

    suspend fun adminQuestions(token: String) =
        getArray("/rest/v1/questions?select=id,subject,topic,question_text&order=created_at.desc", token)

    suspend fun createExam(token: String, title: String, subject: String, duration: Int,
        marks: Double, negative: Double, ids: List<String>, published: Boolean) {
        require(ids.isNotEmpty()) { "Select at least one question." }
        val exam = JSONObject().put("title", title.trim()).put("subject", subject.trim().ifBlank { "All Subjects" })
            .put("duration_minutes", duration).put("marks_per_question", marks)
            .put("negative_marks", negative).put("is_published", published)
        val created = insertRows("/rest/v1/exams", org.json.JSONArray().put(exam), token)
        val examId = created.optJSONObject(0)?.optString("id").orEmpty()
        check(examId.isNotBlank()) { "Exam was created but its ID was not returned." }
        val links = org.json.JSONArray()
        ids.forEachIndexed { index, id ->
            links.put(JSONObject().put("exam_id", examId).put("question_id", id).put("position", index + 1))
        }
        insertRows("/rest/v1/exam_questions", links, token)
    }

    suspend fun publishedExams(token: String) =
        getArray("/rest/v1/exams?select=id,title,subject,duration_minutes,marks_per_question,negative_marks,created_at&is_published=eq.true&order=created_at.desc", token)

    suspend fun startExam(token: String, examId: String): JSONObject {
        val result = post("/rest/v1/rpc/start_mock_exam", JSONObject().put("p_exam_id", examId), token)
        check(result.optString("attempt_id").isNotBlank()) { "Could not create exam attempt." }
        check(result.optLong("started_at_epoch", 0L) > 0L) { "Exam start time missing. Run the latest Supabase exam timer migration." }
        check((result.optJSONArray("questions")?.length() ?: 0) > 0) { "This test has no questions yet. Please contact the administrator." }
        return result
    }

    suspend fun myResults(token: String): org.json.JSONArray =
        getArray("/rest/v1/exam_attempts?select=id,exam_id,started_at,submitted_at,score,correct_count,wrong_count,status,exams(title,subject)&order=started_at.desc", token)

    suspend fun reviewAttempt(token: String, attemptId: String): JSONObject =
        post("/rest/v1/rpc/review_mock_attempt", JSONObject().put("p_attempt_id", attemptId), token)

    suspend fun adminResults(token: String): org.json.JSONArray {
        val result = post("/rest/v1/rpc/admin_mock_results", JSONObject(), token)
        return org.json.JSONArray(result.optString("_raw", "[]"))
    }

    suspend fun submitExam(token: String, attemptId: String, answers: JSONObject) =
        post("/rest/v1/rpc/submit_mock_exam", JSONObject().put("p_attempt_id", attemptId)
            .put("p_answers", answers.optJSONArray("answers") ?: org.json.JSONArray()), token)

}

@Composable
private fun FeatureTile(title: String, description: String, status: String, emoji: String, onClick: () -> Unit = {}) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = Color.White,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 3.dp,
        tonalElevation = 1.dp
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = Color(0xFFF0ECFF),
                shape = RoundedCornerShape(17.dp)
            ) {
                Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = 26.sp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(description, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                Text(if (status == "COMING SOON") "COMING SOON" else "TAP TO OPEN",
                    color = if (status == "COMING SOON") Muted else Purple,
                    fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            }
            Text("›", color = Purple, fontSize = 28.sp, lineHeight = 30.sp)
        }
    }
}


@Composable
private fun SubjectManagementScreen(
    subjects: org.json.JSONArray,
    onBack: () -> Unit,
    loading: Boolean,
    message: String,
    onAdd: (String, String, Boolean) -> Unit,
    onEdit: (String, String, String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    var subjectName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var published by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var editName by remember { mutableStateOf("") }
    var editDescription by remember { mutableStateOf("") }
    var editPublished by remember { mutableStateOf(true) }
    Scaffold(containerColor = Canvas) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextButton(onClick = onBack) { Text("← Back to dashboard") }
            Text("Subject Management", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text("Create subjects students can browse and study.", color = Muted, fontSize = 13.sp)
            Surface(color = Color.White, shape = RoundedCornerShape(22.dp), shadowElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(subjectName, { subjectName = it }, label = { Text("Subject name") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(description, { description = it }, label = { Text("Short description (optional)") },
                        modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = published, onCheckedChange = { published = it })
                        Text("Visible to students", color = Ink)
                    }
                    if (message.isNotBlank()) Text(message, color = Purple, fontSize = 12.sp)
                    Button(onClick = { if (subjectName.trim().isNotBlank()) onAdd(subjectName, description, published) },
                        enabled = !loading && subjectName.trim().isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Add Subject")
                    }
                }
            }
            Text("YOUR SUBJECTS  •  ${subjects.length()}", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (subjects.length() == 0) Text("No subjects yet. Add your first subject above.", color = Muted, fontSize = 13.sp)
            for (i in 0 until subjects.length()) {
                val item = subjects.optJSONObject(i) ?: continue
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Color(0xFFF0ECFF), shape = RoundedCornerShape(14.dp)) {
                            Text("🧬", modifier = Modifier.padding(12.dp), fontSize = 22.sp)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.optString("name"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(item.optString("description").ifBlank { "MLT study subject" }, color = Muted, fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(if (item.optBoolean("is_published")) "LIVE" else "HIDDEN",
                                color = if (item.optBoolean("is_published")) Color(0xFF267343) else Muted,
                                fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Row {
                                TextButton(onClick = {
                                    editing = item
                                    editName = item.optString("name")
                                    editDescription = item.optString("description")
                                    editPublished = item.optBoolean("is_published")
                                }) { Text("Edit", color = Purple) }
                                TextButton(onClick = { deleting = item }) { Text("Delete", color = Color(0xFFB3261E)) }
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { item ->
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text("Edit subject") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(editName, { editName = it }, label = { Text("Subject name") }, singleLine = true)
                OutlinedTextField(editDescription, { editDescription = it }, label = { Text("Description") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(editPublished, { editPublished = it }); Text("Visible to students")
                }
            } },
            confirmButton = { TextButton(onClick = {
                onEdit(item.optString("id"), editName, editDescription, editPublished); editing = null
            }, enabled = editName.isNotBlank()) { Text("Save changes") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } })
    }
    deleting?.let { item ->
        AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("Delete subject?") },
            text = { Text("This removes the subject from the catalogue.") },
            confirmButton = { TextButton(onClick = { onDelete(item.optString("id")); deleting = null }) {
                Text("Delete", color = Color(0xFFB3261E))
            } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
}

@Composable
private fun SubjectStudyScreen(
    subjects: org.json.JSONArray,
    questions: org.json.JSONArray,
    onBack: () -> Unit,
    onSelect: (String) -> Unit
) {
    Scaffold(containerColor = Canvas) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)) {
            TextButton(onClick = onBack) { Text("← Back to dashboard") }
            Text("Study by Subject", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            Text("Choose a subject and practice its published MCQs.", color = Muted, fontSize = 13.sp)
            if (subjects.length() == 0) {
                Surface(color = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Text("Subjects will appear here when the admin adds and publishes them.",
                        color = Muted, modifier = Modifier.padding(18.dp), fontSize = 13.sp)
                }
            }
            for (i in 0 until subjects.length()) {
                val item = subjects.optJSONObject(i) ?: continue
                if (!item.optBoolean("is_published")) continue
                val subjectName = item.optString("name")
                var count = 0
                for (q in 0 until questions.length()) {
                    if (questions.optJSONObject(q)?.optString("subject").equals(subjectName, ignoreCase = true)) count++
                }
                Surface(modifier = Modifier.fillMaxWidth().clickable { onSelect(subjectName) },
                    color = Color.White, shape = RoundedCornerShape(21.dp), shadowElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Color(0xFFF0ECFF), shape = RoundedCornerShape(16.dp)) {
                            Text("🔬", modifier = Modifier.padding(13.dp), fontSize = 24.sp)
                        }
                        Column(Modifier.weight(1f).padding(start = 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(subjectName, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(item.optString("description").ifBlank { "Explore topics and practice questions" },
                                color = Muted, fontSize = 11.sp)
                            Text("$count published MCQs", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("›", color = Purple, fontSize = 27.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionBankScreen(
    token: String,
    onBack: () -> Unit,
    onSave: (String, String, String, List<String>, Int, String, String, Boolean) -> Unit,
    onUpdate: (String, String, String, String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    loading: Boolean,
    message: String,
    saved: Boolean,
    onClearMessage: () -> Unit
) {
    var questionRows by remember { mutableStateOf(org.json.JSONArray()) }
    var loadError by remember { mutableStateOf("") }
    var editingQuestion by remember { mutableStateOf<JSONObject?>(null) }
    var deletingQuestion by remember { mutableStateOf<JSONObject?>(null) }
    var editSubject by remember { mutableStateOf("") }
    var editTopic by remember { mutableStateOf("") }
    var editText by remember { mutableStateOf("") }
    var editPublished by remember { mutableStateOf(false) }
    LaunchedEffect(token) {
        try { questionRows = AuthApi.adminQuestionsFull(token); loadError = "" }
        catch (e: Exception) { loadError = e.message ?: "Could not load saved questions." }
    }
    var subject by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var d by remember { mutableStateOf("") }
    var explanation by remember { mutableStateOf("") }
    var correct by remember { mutableIntStateOf(0) }
    var difficulty by remember { mutableStateOf("Medium") }
    var published by remember { mutableStateOf(false) }

    Scaffold(containerColor = Canvas) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            TextButton(onClick = onBack) { Text("←  Back to dashboard") }
            Text("Question Bank", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("Create a multiple-choice question for MLT students.", color = Muted, fontSize = 13.sp)
            Surface(color = Color.White, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    OutlinedTextField(subject, { subject = it }, label = { Text("Subject (e.g. Hematology)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(question, { question = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                    Text("Answer options", color = Purple, fontWeight = FontWeight.Bold)
                    OutlinedTextField(a, { a = it }, label = { Text("Option A") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(b, { b = it }, label = { Text("Option B") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(c, { c = it }, label = { Text("Option C") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(d, { d = it }, label = { Text("Option D") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text("Correct answer", color = Purple, fontWeight = FontWeight.Bold)
                    listOf("A", "B", "C", "D").forEachIndexed { index, label ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = correct == index, onClick = { correct = index })
                            Text("Option $label")
                        }
                    }
                    OutlinedTextField(explanation, { explanation = it }, label = { Text("Explanation (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Text("Difficulty", color = Purple, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Easy", "Medium", "Hard").forEach { level ->
                            FilterChip(selected = difficulty == level, onClick = { difficulty = level }, label = { Text(level) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = published, onCheckedChange = { published = it })
                        Column {
                            Text("Publish for students", color = Ink, fontWeight = FontWeight.Medium)
                            Text("If off, only admins can see this question.", color = Muted, fontSize = 11.sp)
                        }
                    }
                    if (message.isNotBlank()) Text(message, color = if (saved) Color(0xFF267343) else Color(0xFFB3261E), fontSize = 13.sp)
                    Button(
                        onClick = {
                            onClearMessage()
                            if (subject.isBlank() || question.isBlank() || listOf(a,b,c,d).any { it.isBlank() }) return@Button
                            onSave(subject, topic, question, listOf(a,b,c,d), correct, explanation, difficulty, published)
                        },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Save Question")
                    }
                    if (subject.isBlank() || question.isBlank() || listOf(a,b,c,d).any { it.isBlank() }) {
                        Text("Fill subject, question and all four options before saving.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
            Divider(color = Color(0xFFEAE5F5))
            Text("SAVED QUESTIONS  •  ${questionRows.length()}", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            if (loadError.isNotBlank()) Text(loadError, color = Color(0xFFB3261E), fontSize = 12.sp)
            if (questionRows.length() == 0 && loadError.isBlank()) Text("No saved questions found yet.", color = Muted, fontSize = 12.sp)
            for (i in 0 until questionRows.length()) {
                val item = questionRows.optJSONObject(i) ?: continue
                Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.optString("subject") + " • " + item.optString("topic"), color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(item.optString("question_text"), color = Ink, fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                editingQuestion = item
                                editSubject = item.optString("subject")
                                editTopic = item.optString("topic")
                                editText = item.optString("question_text")
                                editPublished = item.optBoolean("is_published")
                            }) { Text("Edit") }
                            TextButton(onClick = { deletingQuestion = item }) { Text("Delete", color = Color(0xFFB3261E)) }
                        }
                    }
                }
            }
        }
    }
    editingQuestion?.let { item ->
        AlertDialog(onDismissRequest = { editingQuestion = null }, title = { Text("Edit question") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(editSubject, { editSubject = it }, label = { Text("Subject") }, singleLine = true)
                OutlinedTextField(editTopic, { editTopic = it }, label = { Text("Topic") }, singleLine = true)
                OutlinedTextField(editText, { editText = it }, label = { Text("Question") }, minLines = 3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(editPublished, { editPublished = it }); Text("Published for students")
                }
                Text("Answer options and answer key remain unchanged in this quick editor.", color = Muted, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(enabled = editSubject.isNotBlank() && editText.isNotBlank(), onClick = {
                onUpdate(item.optString("id"), editSubject, editTopic, editText, editPublished); editingQuestion = null
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editingQuestion = null }) { Text("Cancel") } })
    }
    deletingQuestion?.let { item ->
        AlertDialog(onDismissRequest = { deletingQuestion = null }, title = { Text("Delete question?") },
            text = { Text("This question will be removed from the question bank. Exams already using it may be affected.") },
            confirmButton = { TextButton(onClick = { onDelete(item.optString("id")); deletingQuestion = null }) { Text("Delete", color = Color(0xFFB3261E)) } },
            dismissButton = { TextButton(onClick = { deletingQuestion = null }) { Text("Cancel") } })
    }
}


private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

private fun parseQuestionPdfText(input: String): String {
    val header = listOf("subject", "topic", "question", "option_a", "option_b", "option_c", "option_d", "correct_option", "explanation", "difficulty")
    val records = mutableListOf<List<String>>()
    val current = linkedMapOf<String, String>()
    var activeKey: String? = null
    val aliases = mapOf(
        "subject" to "subject", "topic" to "topic", "question" to "question",
        "a" to "option_a", "option a" to "option_a", "option_a" to "option_a",
        "option a" to "option_a", "option b" to "option_b", "option c" to "option_c", "option d" to "option_d",
        "b" to "option_b", "option_b" to "option_b",
        "c" to "option_c", "option_c" to "option_c",
        "d" to "option_d", "option_d" to "option_d",
        "correct" to "correct_option", "answer" to "correct_option",
        "correct option" to "correct_option", "explanation" to "explanation", "difficulty" to "difficulty"
    )
    fun saveRecord() {
        if (current["question"].orEmpty().isNotBlank()) {
            records.add(header.map { current[it].orEmpty() }.toMutableList().also {
                if (it[9].isBlank()) it[9] = "Medium"
            })
        }
        current.clear()
        activeKey = null
    }
    input.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.isBlank()) return@forEach
        val match = Regex("(?i)^([a-z_ ]+)\\s*[:.)-]\\s*(.*)$").matchEntire(line)
        val key = match?.let { aliases[it.groupValues[1].trim().lowercase()] }
        if (key != null) {
            if (key == "subject" && current["question"].orEmpty().isNotBlank()) saveRecord()
            current[key] = match!!.groupValues[2].trim()
            activeKey = key
        } else if (activeKey != null) {
            val previous = current[activeKey].orEmpty()
            current[activeKey!!] = listOf(previous, line).filter { it.isNotBlank() }.joinToString(" ")
        }
    }
    saveRecord()
    return (listOf(header) + records).joinToString("\n") { row -> row.joinToString(",") { csvCell(it) } }
}

private fun normalizeQuestionDifficulty(value: String): String {
    return when (value.trim().lowercase().replace('_', ' ').replace('-', ' ')) {
        "easy", "beginner" -> "Easy"
        "medium", "moderate", "normal" -> "Medium"
        "hard", "difficult", "very hard", "advanced clinical application" -> "Hard"
        "advanced", "expert" -> "Advanced"
        else -> "Medium"
    }
}

private fun parseQuestionCsv(input: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        when {
            ch == '"' && quoted && i + 1 < input.length && input[i + 1] == '"' -> { cell.append('"'); i++ }
            ch == '"' -> quoted = !quoted
            ch == ',' && !quoted -> { row.add(cell.toString().trim()); cell.setLength(0) }
            (ch == '\n' || ch == '\r') && !quoted -> {
                row.add(cell.toString().trim()); cell.setLength(0)
                if (row.any { it.isNotBlank() }) rows.add(row.toList())
                row.clear()
                if (ch == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
            }
            else -> cell.append(ch)
        }
        i++
    }
    row.add(cell.toString().trim())
    if (row.any { it.isNotBlank() }) rows.add(row.toList())
    return rows
}

@Composable
private fun BulkImportScreen(onBack: () -> Unit, loading: Boolean, message: String,
    onImport: (org.json.JSONArray, Boolean) -> Unit) {
    var csv by remember { mutableStateOf("") }
    var publish by remember { mutableStateOf(false) }
    var fileMessage by remember { mutableStateOf("") }
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                val isPdf = mime == "application/pdf" || uri.lastPathSegment.orEmpty().lowercase().endsWith(".pdf")
                if (isPdf) {
                    PDFBoxResourceLoader.init(context)
                    val extracted = context.contentResolver.openInputStream(uri)?.use { stream ->
                        PDDocument.load(stream).use { document ->
                            require(document.numberOfPages <= 100) { "PDF is limited to 100 pages." }
                            PDFTextStripper().getText(document)
                        }
                    } ?: throw IllegalStateException("Could not open the selected PDF.")
                    require(extracted.isNotBlank()) { "No selectable text found. Scanned/image-only PDFs are not supported yet." }
                    csv = parseQuestionPdfText(extracted)
                    fileMessage = "PDF text extracted. Review detected questions before importing."
                } else {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Could not open the selected file.")
                    require(bytes.size <= 5 * 1024 * 1024) { "Selected file must be 5 MB or smaller." }
                    csv = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
                    fileMessage = "CSV loaded. Please check the detected rows before importing."
                }
            } catch (e: Exception) {
                fileMessage = e.message ?: "Could not read this file. Choose a text-based PDF or UTF-8 CSV."
            }
        }
    }
    val parsed = remember(csv) { parseQuestionCsv(csv) }
    val header = parsed.firstOrNull().orEmpty().map { it.trim().lowercase().replace(Regex("[^a-z0-9]+"), "") }
    fun column(vararg names: String, fallback: Int): Int {
        val found = header.indexOfFirst { it in names }
        return if (found >= 0) found else fallback
    }
    val indexes = listOf(
        column("subject", fallback = 0), column("topic", fallback = 1),
        column("question", "questiontext", fallback = 2),
        column("a", "optiona", "option1", fallback = 3),
        column("b", "optionb", "option2", fallback = 4),
        column("c", "optionc", "option3", fallback = 5),
        column("d", "optiond", "option4", fallback = 6),
        column("correct", "correctanswer", "correctoption", "answer", fallback = 7),
        column("explanation", fallback = 8), column("difficulty", "level", fallback = 9)
    )
    val dataRows = parsed.drop(1).mapNotNull { cells ->
        fun cell(index: Int) = cells.getOrElse(index) { "" }.trim()
        val normalized = indexes.map { cell(it) }
        if (normalized[0].isNotBlank() && normalized[2].isNotBlank() &&
            (3..6).all { normalized[it].isNotBlank() } &&
            normalized[7].uppercase() in setOf("A", "B", "C", "D", "0", "1", "2", "3")) normalized
        else null
    }
    Scaffold(containerColor = Canvas) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onBack) { Text("← Back to dashboard") }
            Text("Bulk Question Import", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Import MCQs from CSV or a text-based PDF. Excel files can be saved as CSV first.", color = Muted, fontSize = 13.sp)
            Surface(color = Color.White, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CSV COLUMN ORDER", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("subject, topic, question, option_a, option_b, option_c, option_d, correct_option, explanation, difficulty",
                        color = Ink, fontSize = 12.sp)
                    Text("Use A/B/C/D (or 0/1/2/3) for correct_option. First row must be the header. Quote cells containing commas.", color = Muted, fontSize = 11.sp)
                }
            }
            Surface(color = Color(0xFFF5F0FF), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("PDF QUESTION FORMAT — EXAMPLE", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text(
                        "Subject: Hematology\nTopic: CBC\nQuestion: Which cell carries oxygen?\nA: RBC\nB: WBC\nC: Platelets\nD: Plasma\nCorrect: A\nExplanation: RBC contains hemoglobin.\nDifficulty: Easy",
                        color = Ink, fontSize = 12.sp
                    )
                    Text("Keep each label on its own line. Start every new question with Subject:. PDF must contain selectable text; scanned photos are not supported.", color = Muted, fontSize = 11.sp)
                }
            }
            OutlinedButton(
                onClick = { filePicker.launch(arrayOf("text/*", "application/pdf", "application/vnd.ms-excel", "application/csv", "text/csv", "application/octet-stream")) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Choose CSV or PDF File") }
            if (fileMessage.isNotBlank()) Text(fileMessage, color = Purple, fontSize = 12.sp)
            OutlinedTextField(csv, { csv = it }, label = { Text("Or paste CSV content here") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 190.dp), minLines = 8)
            Text("Valid question rows detected: ${dataRows.size}", color = Purple, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(publish, { publish = it })
                Text("Publish imported questions immediately", color = Ink, fontSize = 13.sp)
            }
            if (message.isNotBlank()) Text(message, color = if (message.contains("success", true)) Color(0xFF267343) else Color(0xFFB3261E), fontSize = 12.sp)
            Button(onClick = {
                val payload = org.json.JSONArray()
                dataRows.forEach { cells ->
                    val answer = cells[7].trim().uppercase()
                    val correct = when (answer) { "A" -> 0; "B" -> 1; "C" -> 2; "D" -> 3; else -> answer.toIntOrNull() ?: -1 }
                    if (correct in 0..3) {
                        payload.put(JSONObject().put("subject", cells[0]).put("topic", cells[1])
                            .put("question_text", cells[2]).put("options", org.json.JSONArray(listOf(cells[3],cells[4],cells[5],cells[6])))
                            .put("correct_option", correct).put("explanation", cells[8])
                            .put("difficulty", normalizeQuestionDifficulty(cells[9]))
                            .put("is_published", publish))
                    }
                }
                if (payload.length() == 0) {
                    fileMessage = "No valid questions found. Check the CSV header, four options, and Correct column (A/B/C/D)."
                } else {
                    onImport(payload, publish)
                }
            }, enabled = !loading && dataRows.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(if (loading) "Importing..." else "Import Questions")
            }
            Text("PDF format: Subject:, Topic:, Question:, A:, B:, C:, D:, Correct:, Explanation:, Difficulty: (one field per line). Scanned/image-only PDFs are not supported. Rows with missing options or invalid answers are skipped.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PerformanceScreen(results: org.json.JSONArray, onBack: () -> Unit) {
    val submitted = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
        .filter { it.optString("status") == "submitted" }
    val attempts = submitted.size
    val correct = submitted.sumOf { it.optInt("correct_count") }
    val wrong = submitted.sumOf { it.optInt("wrong_count") }
    val total = correct + wrong
    val accuracy = if (total > 0) correct * 100 / total else 0
    val students = submitted.map { it.optString("student_email") }.filter { it.isNotBlank() }.distinct().size
    val subjectStats = submitted.groupBy { it.optString("subject").ifBlank { "Unspecified" } }
    val studentStats = submitted.groupBy { it.optString("student_email").ifBlank { "Unknown student" } }
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back to dashboard") }
        Text("Performance Analysis", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Based on submitted mock-test attempts.", color = Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("Attempts" to attempts.toString(), "Students" to students.toString()).forEach { (label, value) ->
                Surface(Modifier.weight(1f), color = Color.White, shape = RoundedCornerShape(15.dp)) {
                    Column(Modifier.padding(14.dp)) { Text(value, color = Purple, fontSize = 23.sp, fontWeight = FontWeight.Bold); Text(label, color = Muted, fontSize = 11.sp) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("Correct" to correct.toString(), "Wrong" to wrong.toString(), "Accuracy" to "$accuracy%").forEach { (label, value) ->
                Surface(Modifier.weight(1f), color = Color.White, shape = RoundedCornerShape(15.dp)) {
                    Column(Modifier.padding(12.dp)) { Text(value, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text(label, color = Muted, fontSize = 10.sp) }
                }
            }
        }
        Text("SUBJECT-WISE PERFORMANCE", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        if (subjectStats.isEmpty()) Text("No submitted attempts available yet.", color = Muted)
        subjectStats.toSortedMap().forEach { (subject, items) ->
            val c = items.sumOf { it.optInt("correct_count") }
            val w = items.sumOf { it.optInt("wrong_count") }
            val pct = if (c + w > 0) c * 100 / (c + w) else 0
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(subject, color = Ink, fontWeight = FontWeight.Bold)
                    Text("${items.size} attempts • ${c} correct • ${w} wrong • ${pct}% accuracy", color = Muted, fontSize = 12.sp)
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth(), color = Purple)
                }
            }
        }
        Text("STUDENT ACTIVITY", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        studentStats.toList().sortedByDescending { it.second.size }.forEach { (email, items) ->
            val c = items.sumOf { it.optInt("correct_count") }; val w = items.sumOf { it.optInt("wrong_count") }
            val pct = if (c + w > 0) c * 100 / (c + w) else 0
            Text("$email • ${items.size} tests • $pct% accuracy", color = Ink, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PracticeScreen(
    questions: org.json.JSONArray,
    onBack: () -> Unit,
    onCheckAnswer: suspend (String, Int) -> JSONObject
) {
    var selectedSubject by remember { mutableStateOf("All") }
    var index by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(-1) }
    var checked by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var answerResult by remember { mutableStateOf<JSONObject?>(null) }
    var answerError by remember { mutableStateOf("") }
    val practiceScope = rememberCoroutineScope()
    val subjects = remember(questions.length()) {
        val values = linkedSetOf("All")
        for (i in 0 until questions.length()) values.add(questions.optJSONObject(i)?.optString("subject").orEmpty())
        values.filter { it.isNotBlank() }.toList()
    }
    val filtered = remember(questions.length(), selectedSubject) {
        (0 until questions.length()).mapNotNull { questions.optJSONObject(it) }
            .filter { selectedSubject == "All" || it.optString("subject") == selectedSubject }
    }
    val item = filtered.getOrNull(index)
    Scaffold(containerColor = Canvas) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TextButton(onClick = onBack) { Text("←  Back to dashboard") }
            Text("Practice MCQs", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("Choose a subject and practice published questions.", color = Muted, fontSize = 13.sp)
            if (subjects.size > 1) {
                Text("SUBJECT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    subjects.forEach { subject ->
                        FilterChip(selected = selectedSubject == subject, onClick = {
                            selectedSubject = subject; index = 0; selected = -1; checked = false; answerResult = null; answerError = ""
                        }, label = { Text(subject) })
                    }
                }
            }
            if (item == null) {
                Surface(color = Color.White, shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No published questions yet", color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Ask your administrator to publish questions in the Question Bank.", color = Muted, fontSize = 13.sp)
                    }
                }
            } else {
                val options = item.optJSONArray("options") ?: org.json.JSONArray()
                Surface(color = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 1.dp) {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.optString("subject"), color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(item.optString("difficulty"), color = Muted, fontSize = 11.sp)
                        }
                        Text(item.optString("topic"), color = Muted, fontSize = 11.sp)
                        Text("Question ${index + 1} of ${filtered.size}", color = Muted, fontSize = 11.sp)
                        Text(item.optString("question_text"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                        for (i in 0 until minOf(options.length(), 4)) {
                            val label = listOf("A", "B", "C", "D")[i]
                            val result = answerResult
                            val correctOption = result?.optInt("correct_option", -1) ?: -1
                            val isCorrect = checked && i == correctOption
                            val isWrong = checked && selected == i && i != correctOption
                            val bg = when { isCorrect -> Color(0xFFE4F5E9); isWrong -> Color(0xFFFFE9E7); selected == i -> Color(0xFFECE7FF); else -> Canvas }
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable(enabled = !checked) { selected = i },
                                color = bg, shape = RoundedCornerShape(13.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (selected == i || isCorrect) Purple else Color(0xFFE7E5EF))
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected == i, onClick = { if (!checked) selected = i }, enabled = !checked)
                                    Text("$label. ${options.optString(i)}", color = Ink, fontSize = 13.sp)
                                }
                            }
                        }
                        if (checked) {
                            val result = answerResult
                            val correct = result?.optBoolean("is_correct", false) == true
                            Text(if (correct) "Correct answer! 🎉" else "Not quite. Try the next question.",
                                color = if (correct) Color(0xFF267343) else Color(0xFFB3261E), fontWeight = FontWeight.Bold)
                            val explanation = result?.optString("explanation").orEmpty()
                            if (explanation.isNotBlank()) {
                                Text("Explanation: $explanation", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                            if (answerError.isNotBlank()) Text(answerError, color = Color(0xFFB3261E), fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                if (!checked) {
                                    checking = true
                                    answerError = ""
                                    practiceScope.launch {
                                        try {
                                            answerResult = onCheckAnswer(item.optString("id"), selected)
                                            checked = true
                                        } catch (e: Exception) {
                                            answerError = e.message ?: "Could not check answer. Please retry."
                                        } finally { checking = false }
                                    }
                                } else {
                                    index = (index + 1) % filtered.size
                                    selected = -1; checked = false; answerResult = null; answerError = ""
                                }
                            },
                            enabled = !checking && (checked || selected >= 0),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text(if (checking) "Checking..." else if (checked) if (index == filtered.lastIndex) "Finish / Restart" else "Next Question" else "Check Answer") }
                    }
                }
            }
            Text("Practice mode • Answers and explanations appear after checking.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ExamManagerScreen(token: String, onBack: () -> Unit, onSave: (String,String,Int,Double,Double,List<String>,Boolean) -> Unit,
    onUpdate: (String,String,String,Int,Double,Double,Boolean) -> Unit, onDelete: (String) -> Unit,
    loading: Boolean, message: String) {
    var existingExams by remember { mutableStateOf(org.json.JSONArray()) }
    var editingExam by remember { mutableStateOf<JSONObject?>(null) }
    var deletingExam by remember { mutableStateOf<JSONObject?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editSubject by remember { mutableStateOf("") }
    var editDuration by remember { mutableStateOf("60") }
    var editMarks by remember { mutableStateOf("1") }
    var editNegative by remember { mutableStateOf("0") }
    var editPublished by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("60") }
    var marks by remember { mutableStateOf("1") }
    var negative by remember { mutableStateOf("0") }
    var published by remember { mutableStateOf(false) }
    var pool by remember { mutableStateOf(org.json.JSONArray()) }
    val selected = remember { mutableStateListOf<String>() }
    var loadError by remember { mutableStateOf("") }
    LaunchedEffect(token) {
        try {
            pool = AuthApi.adminQuestions(token)
            existingExams = AuthApi.adminExams(token)
        } catch (e: Exception) { loadError = e.message ?: "Could not load questions or exams." }
    }
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back to dashboard") }
        Text("Exam Manager", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Create a mock test from your Question Bank.", color = Muted, fontSize = 13.sp)
        OutlinedTextField(title, { title = it }, label = { Text("Exam title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(subject, { subject = it }, label = { Text("Subject (e.g. Hematology)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(duration, { duration = it }, label = { Text("Minutes") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(marks, { marks = it }, label = { Text("Marks / Q") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(negative, { negative = it }, label = { Text("Negative") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(published, { published = it })
            Text("Publish immediately", color = Ink, fontSize = 13.sp)
        }
        Text("SELECT QUESTIONS  •  ${selected.size} selected", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        if (loadError.isNotBlank()) Text(loadError, color = Color(0xFFB3261E), fontSize = 12.sp)
        if (pool.length() == 0 && loadError.isBlank()) Text("No questions found. Add questions in Question Bank first.", color = Muted)
        for (i in 0 until pool.length()) {
            val q = pool.optJSONObject(i) ?: continue
            val id = q.optString("id")
            Surface(color = Color.White, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.clickable { if (selected.contains(id)) selected.remove(id) else selected.add(id) }
                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(selected.contains(id), { if (it) selected.add(id) else selected.remove(id) })
                    Column(Modifier.weight(1f)) {
                        Text(q.optString("subject") + " • " + q.optString("topic"), color = Purple, fontSize = 10.sp)
                        Text(q.optString("question_text"), color = Ink, fontSize = 12.sp, maxLines = 2)
                    }
                }
            }
        }
        if (message.isNotBlank()) Text(message, color = if (message.contains("success", true)) Color(0xFF267343) else Color(0xFFB3261E), fontSize = 12.sp)
        Button(onClick = {
            val d = duration.toIntOrNull(); val m = marks.toDoubleOrNull(); val n = negative.toDoubleOrNull()
            if (title.isBlank()) loadError = "Enter exam title."
            else if (d == null || d !in 1..300 || m == null || m <= 0 || n == null || n < 0) loadError = "Check duration and marks values."
            else if (selected.isEmpty()) loadError = "Select at least one question."
            else { loadError = ""; onSave(title, subject, d, m, n, selected.toList(), published) }
        }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (loading) "Saving..." else "Save Exam")
        }
        Text("Note: Unpublished exams stay hidden from students.", color = Muted, fontSize = 11.sp)
        Divider(color = Color(0xFFEAE5F5))
        Text("CREATED EXAMS  •  ${existingExams.length()}", color = Purple, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        if (existingExams.length() == 0) Text("No exams created yet.", color = Muted, fontSize = 12.sp)
        for (i in 0 until existingExams.length()) {
            val item = existingExams.optJSONObject(i) ?: continue
            Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.optString("title"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(item.optString("subject") + " • " + item.optInt("duration_minutes") + " min • " +
                        (if (item.optBoolean("is_published")) "PUBLISHED" else "DRAFT"), color = Muted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            editingExam = item
                            editTitle = item.optString("title")
                            editSubject = item.optString("subject")
                            editDuration = item.optInt("duration_minutes", 60).toString()
                            editMarks = item.optDouble("marks_per_question", 1.0).toString()
                            editNegative = item.optDouble("negative_marks", 0.0).toString()
                            editPublished = item.optBoolean("is_published")
                        }) { Text("Edit") }
                        TextButton(onClick = { deletingExam = item }) { Text("Delete", color = Color(0xFFB3261E)) }
                    }
                }
            }
        }
    }
    editingExam?.let { item ->
        AlertDialog(onDismissRequest = { editingExam = null }, title = { Text("Edit mock exam") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(editTitle, { editTitle = it }, label = { Text("Exam title") }, singleLine = true)
                OutlinedTextField(editSubject, { editSubject = it }, label = { Text("Subject") }, singleLine = true)
                OutlinedTextField(editDuration, { editDuration = it }, label = { Text("Duration (minutes)") }, singleLine = true)
                OutlinedTextField(editMarks, { editMarks = it }, label = { Text("Marks per question") }, singleLine = true)
                OutlinedTextField(editNegative, { editNegative = it }, label = { Text("Negative marks") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(editPublished, { editPublished = it }); Text("Published for students")
                }
                Text("Question selection stays as originally created.", color = Muted, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(enabled = editTitle.isNotBlank() && (editDuration.toIntOrNull() ?: 0) in 1..300 &&
                (editMarks.toDoubleOrNull() ?: 0.0) > 0 && (editNegative.toDoubleOrNull() ?: -1.0) >= 0, onClick = {
                onUpdate(item.optString("id"), editTitle, editSubject, editDuration.toInt(), editMarks.toDouble(),
                    editNegative.toDouble(), editPublished); editingExam = null
            }) { Text("Save changes") } },
            dismissButton = { TextButton(onClick = { editingExam = null }) { Text("Cancel") } })
    }
    deletingExam?.let { item ->
        AlertDialog(onDismissRequest = { deletingExam = null }, title = { Text("Delete mock exam?") },
            text = { Text("This removes the exam setup. If students have attempts, the server may block deletion to protect their result history.") },
            confirmButton = { TextButton(onClick = { onDelete(item.optString("id")); deletingExam = null }) { Text("Delete", color = Color(0xFFB3261E)) } },
            dismissButton = { TextButton(onClick = { deletingExam = null }) { Text("Cancel") } })
    }
}

@Composable
private fun MockTestsScreen(exams: org.json.JSONArray, onBack: () -> Unit, onStart: (String) -> Unit,
    loading: Boolean, message: String) {
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack) { Text("← Back to dashboard") }
        Text("Mock Tests", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Choose a published test to begin.", color = Muted, fontSize = 13.sp)
        if (message.isNotBlank()) Text(message, color = Color(0xFFB3261E), fontSize = 12.sp)
        if (exams.length() == 0) Text("No mock tests published yet. Please check again later.", color = Muted)
        for (i in 0 until exams.length()) {
            val exam = exams.optJSONObject(i) ?: continue
            Surface(color = Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(exam.optString("title"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(exam.optString("subject"), color = Purple, fontSize = 12.sp)
                    Text("${exam.optInt("duration_minutes")} minutes  •  ${exam.optDouble("marks_per_question")} marks/question  •  Negative: ${exam.optDouble("negative_marks")}",
                        color = Muted, fontSize = 12.sp)
                    Button(onClick = { onStart(exam.optString("id")) }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                        Text("Start Test")
                    }
                }
            }
        }
    }
}

@Composable
private fun MockExamAttemptScreen(data: JSONObject, onSubmit: (JSONObject) -> Unit, onProgress: (JSONObject, Int) -> Unit, onBack: () -> Unit, loading: Boolean, message: String) {
    val questions = data.optJSONArray("questions") ?: org.json.JSONArray()
    val answers = remember(data) {
        mutableStateMapOf<String, Int>().apply {
            val saved = data.optJSONArray("_saved_answers") ?: org.json.JSONArray()
            for (i in 0 until saved.length()) {
                val item = saved.optJSONObject(i) ?: continue
                val id = item.optString("question_id")
                if (id.isNotBlank() && item.optInt("selected_option", -1) in 0..3) put(id, item.optInt("selected_option"))
            }
        }
    }
    var index by remember(data) { mutableIntStateOf(data.optInt("_saved_index", 0).coerceIn(0, (questions.length() - 1).coerceAtLeast(0))) }
    fun persistProgress() {
        val arr = org.json.JSONArray()
        answers.forEach { (id, choice) -> arr.put(JSONObject().put("question_id", id).put("selected_option", choice)) }
        onProgress(JSONObject().put("answers", arr), index)
    }
    val durationSeconds = data.optInt("duration_minutes", 60) * 60
    val startedAt = data.optLong("started_at_epoch", System.currentTimeMillis() / 1000L)
    var remaining by remember { mutableIntStateOf((durationSeconds - (System.currentTimeMillis() / 1000L - startedAt)).coerceAtLeast(0L).toInt()) }
    var submitted by remember { mutableStateOf(false) }
    LaunchedEffect(data) {
        while (remaining > 0 && !submitted) { kotlinx.coroutines.delay(1000); remaining-- }
        if (remaining <= 0 && !submitted) {
            submitted = true
            val arr = org.json.JSONArray()
            answers.forEach { (id, choice) -> arr.put(JSONObject().put("question_id", id).put("selected_option", choice)) }
            onSubmit(JSONObject().put("answers", arr))
        }
    }
    val q = questions.optJSONObject(index)
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("MOCK TEST", color = Purple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')} remaining", color = if (remaining < 60) Color(0xFFB3261E) else Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Question ${index + 1} of ${questions.length()}", color = Muted, fontSize = 12.sp)
        if (q != null) {
            Text(q.optString("question_text"), color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            val opts = q.optJSONArray("options") ?: org.json.JSONArray()
            for (i in 0 until minOf(4, opts.length())) {
                Row(Modifier.fillMaxWidth().clickable { answers[q.optString("id")] = i; persistProgress() }
                    .background(if (answers[q.optString("id")] == i) Color(0xFFECE7FF) else Color.White, RoundedCornerShape(12.dp))
                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(answers[q.optString("id")] == i, { answers[q.optString("id")] = i; persistProgress() })
                    Text("${listOf("A","B","C","D")[i]}. ${opts.optString(i)}", color = Ink, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = { index = (index - 1).coerceAtLeast(0); persistProgress() }, enabled = index > 0) { Text("Previous") }
            Button(onClick = { index = (index + 1).coerceAtMost(questions.length() - 1); persistProgress() }, enabled = index < questions.length() - 1) { Text("Next") }
        }
        if (message.isNotBlank()) Text(message, color = Color(0xFFB3261E), fontSize = 12.sp)
        Button(onClick = {
            submitted = true
            val arr = org.json.JSONArray()
            answers.forEach { (id, choice) -> arr.put(JSONObject().put("question_id", id).put("selected_option", choice)) }
            onSubmit(JSONObject().put("answers", arr))
        }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text(if (loading) "Submitting..." else if (submitted) "Retry Submission" else "Submit Test")
        }
    }
}

@Composable
private fun MyResultsScreen(results: org.json.JSONArray, onBack: () -> Unit, onReview: (String) -> Unit, loading: Boolean, message: String) {
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back to dashboard") }
        Text("My Results", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Your mock test attempts and scores.", color = Muted, fontSize = 13.sp)
        if (message.isNotBlank()) Text(message, color = Color(0xFFB3261E), fontSize = 12.sp)
        if (loading) CircularProgressIndicator(color = Purple)
        else if (results.length() == 0) Text("No submitted tests yet. Complete a mock test to see your result here.", color = Muted)
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val exam = item.optJSONObject("exams")
            Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(exam?.optString("title").orEmpty().ifBlank { "Mock Test" }, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(exam?.optString("subject").orEmpty(), color = Purple, fontSize = 12.sp)
                    Text("Score: ${item.optString("score", "—")}  •  Correct: ${item.optInt("correct_count")}  •  Wrong: ${item.optInt("wrong_count")}",
                        color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Status: ${item.optString("status")}", color = Muted, fontSize = 11.sp)
                    Text("Submitted: ${item.optString("submitted_at").ifBlank { "Not submitted" }}", color = Muted, fontSize = 10.sp)
                    if (item.optString("status") == "submitted") {
                        TextButton(onClick = { onReview(item.optString("id")) }) { Text("Review Answers") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttemptReviewScreen(data: JSONObject, onBack: () -> Unit, loading: Boolean) {
    val questions = data.optJSONArray("questions") ?: org.json.JSONArray()
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back") }
        Text("Answer Review", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Score: ${data.optString("score")}  •  Correct: ${data.optInt("correct_count")}  •  Wrong: ${data.optInt("wrong_count")}",
            color = Purple, fontWeight = FontWeight.Bold)
        if (loading) CircularProgressIndicator(color = Purple)
        for (i in 0 until questions.length()) {
            val q = questions.optJSONObject(i) ?: continue
            val correct = q.optInt("correct_option", -1)
            val selected = q.optInt("selected_option", -1)
            val opts = q.optJSONArray("options") ?: org.json.JSONArray()
            Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Q${i + 1}. ${q.optString("question_text")}", color = Ink, fontWeight = FontWeight.SemiBold)
                    for (k in 0 until opts.length()) {
                        val isCorrect = k == correct
                        val isSelectedWrong = k == selected && selected != correct
                        Text("${listOf("A","B","C","D").getOrElse(k) { "Option" }}. ${opts.optString(k)}" +
                            if (isCorrect) "  ✓ Correct answer" else if (isSelectedWrong) "  ✗ Your answer" else "",
                            color = if (isCorrect) Color(0xFF267343) else if (isSelectedWrong) Color(0xFFB3261E) else Ink,
                            fontSize = 13.sp)
                    }
                    if (selected < 0) Text("Not answered", color = Muted, fontSize = 12.sp)
                    if (q.optString("explanation").isNotBlank()) Text("Explanation: ${q.optString("explanation")}", color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun AdminResultsScreen(results: org.json.JSONArray, onBack: () -> Unit, onReview: (String) -> Unit, loading: Boolean, message: String) {
    Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("← Back to dashboard") }
        Text("Student Results", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("All mock test attempts", color = Muted, fontSize = 13.sp)
        if (message.isNotBlank()) Text(message, color = Color(0xFFB3261E), fontSize = 12.sp)
        if (loading) CircularProgressIndicator(color = Purple)
        else if (results.length() == 0) Text("No student attempts yet.", color = Muted)
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.optString("student_email"), color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(item.optString("exam_title"), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(item.optString("subject"), color = Muted, fontSize = 12.sp)
                    Text("Score: ${item.optString("score", "—")}  •  Correct: ${item.optInt("correct_count")}  •  Wrong: ${item.optInt("wrong_count")}",
                        color = Ink, fontSize = 13.sp)
                    Text("Status: ${item.optString("status")}", color = Muted, fontSize = 11.sp)
                    if (item.optString("status") == "submitted") {
                        TextButton(onClick = { onReview(item.optString("attempt_id")) }) { Text("Review Answers") }
                    }
                }
            }
        }
    }
}

@Composable
fun MltExamApp(context: Context) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var signup by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var signedIn by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf("student") }
    var accountEmail by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var showQuestionBank by remember { mutableStateOf(false) }
    var showSubjectManager by remember { mutableStateOf(false) }
    var showSubjectStudy by remember { mutableStateOf(false) }
    var subjects by remember { mutableStateOf(org.json.JSONArray()) }
    var accountName by remember { mutableStateOf("") }
    var showPractice by remember { mutableStateOf(false) }
    var showExamManager by remember { mutableStateOf(false) }
    var showMockTests by remember { mutableStateOf(false) }
    var showMyResults by remember { mutableStateOf(false) }
    var showAdminResults by remember { mutableStateOf(false) }
    var showBulkImport by remember { mutableStateOf(false) }
    var showPerformance by remember { mutableStateOf(false) }
    var myResults by remember { mutableStateOf(org.json.JSONArray()) }
    var adminResults by remember { mutableStateOf(org.json.JSONArray()) }
    var reviewData by remember { mutableStateOf<JSONObject?>(null) }
    var activeExam by remember { mutableStateOf<JSONObject?>(null) }
    var confirmLeaveExam by remember { mutableStateOf(false) }
    var mockExams by remember { mutableStateOf(org.json.JSONArray()) }
    var practiceQuestions by remember { mutableStateOf(org.json.JSONArray()) }
    var questionSaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val session = AuthApi.restore(context)
        if (session != null) {
            accountEmail = session.second
            role = try { AuthApi.role(session.first) } catch (_: Exception) { "student" }
            accountName = try { AuthApi.profileName(session.first) } catch (_: Exception) { "" }
            if (role == "student") activeExam = SecureSession.loadActive(context)
            signedIn = true
        }
        loading = false
    }

    val hasOpenScreen = showQuestionBank || showSubjectManager || showSubjectStudy ||
        showPractice || showExamManager || showMockTests || showMyResults ||
        showAdminResults || showBulkImport || showPerformance ||
        reviewData != null || activeExam != null
    BackHandler(enabled = signedIn && hasOpenScreen) {
        when {
            showPractice -> showPractice = false
            showSubjectManager -> showSubjectManager = false
            showSubjectStudy -> showSubjectStudy = false
            reviewData != null -> reviewData = null
            showBulkImport -> showBulkImport = false
            showPerformance -> showPerformance = false
            showAdminResults -> showAdminResults = false
            showMyResults -> showMyResults = false
            activeExam != null -> confirmLeaveExam = true
            showExamManager -> showExamManager = false
            showMockTests -> showMockTests = false
            showQuestionBank -> showQuestionBank = false
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Purple, background = Canvas, surface = Color.White, onSurface = Ink)) {
        if (confirmLeaveExam && activeExam != null) {
            AlertDialog(
                onDismissRequest = { confirmLeaveExam = false },
                title = { Text("Leave this exam?") },
                text = { Text("Your answers and timer are saved. You can resume this exam later from where you left.") },
                confirmButton = {
                    TextButton(onClick = { confirmLeaveExam = false; activeExam = null }) {
                        Text("Leave exam", color = Purple)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmLeaveExam = false }) { Text("Continue exam") }
                }
            )
        }
        if (loading) {
            Box(Modifier.fillMaxSize().background(Canvas), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Purple)
            }
        } else if (signedIn && role == "student" && showPractice) {
            PracticeScreen(questions = practiceQuestions, onBack = { showPractice = false }, onCheckAnswer = { questionId, choice ->
                val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                check(token.isNotBlank()) { "Session expired. Please sign in again." }
                AuthApi.checkPracticeAnswer(token, questionId, choice)
            })
        } else if (signedIn && reviewData != null) {
            AttemptReviewScreen(data = reviewData!!, onBack = { reviewData = null }, loading = loading)
        } else if (signedIn && role == "admin" && showBulkImport) {
            BulkImportScreen(onBack = { showBulkImport = false }, loading = loading, message = message,
                onImport = { rows, _ ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            val count = AuthApi.importQuestions(token, rows)
                            message = "Import success: $count questions added."
                            showBulkImport = false
                        } catch (e: Exception) { message = e.message ?: "Import failed." }
                        loading = false
                    }
                })
        } else if (signedIn && role == "admin" && showPerformance) {
            PerformanceScreen(results = adminResults, onBack = { showPerformance = false })
        } else if (signedIn && role == "admin" && showAdminResults) {
            AdminResultsScreen(results = adminResults, onBack = { showAdminResults = false }, loading = loading, message = message,
                onReview = { attemptId -> scope.launch { loading = true; try { val token = SecureSession.load(context)?.optString("access_token").orEmpty(); reviewData = AuthApi.reviewAttempt(token, attemptId) } catch(e: Exception) { message = e.message ?: "Could not load answer review." }; loading = false } })
        } else if (signedIn && role == "student" && showMyResults) {
            MyResultsScreen(results = myResults, onBack = { showMyResults = false }, onReview = { attemptId -> scope.launch { loading = true; try { val token = SecureSession.load(context)?.optString("access_token").orEmpty(); reviewData = AuthApi.reviewAttempt(token, attemptId) } catch(e: Exception) { message = e.message ?: "Could not load answer review." }; loading = false } }, loading = loading, message = message)
        } else if (signedIn && activeExam != null) {
            MockExamAttemptScreen(data = activeExam!!, onBack = { confirmLeaveExam = true }, loading = loading, message = message, onProgress = { progress, qIndex ->
                activeExam?.put("_saved_answers", progress.optJSONArray("answers"))
                activeExam?.put("_saved_index", qIndex)
                activeExam?.let { SecureSession.saveActive(context, it) }
            }, onSubmit = { answerData ->
                scope.launch { loading = true; try {
                    val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                    val result = AuthApi.submitExam(token, activeExam!!.optString("attempt_id"), answerData)
                    message = "Test submitted! Score: " + result.optString("score") + " • Correct: " + result.optString("correct") + " • Wrong: " + result.optString("wrong")
                    activeExam = null
                    SecureSession.clearActive(context)
                    myResults = AuthApi.myResults(token)
                    showMyResults = true
                } catch (e: Exception) { message = e.message ?: "Could not submit test." }
                loading = false }
            })
        } else if (signedIn && role == "admin" && showExamManager) {
            ExamManagerScreen(token = SecureSession.load(context)?.optString("access_token").orEmpty(),
                onBack = { showExamManager = false }, loading = loading, message = message,
                onSave = { title, subject, duration, marks, negative, ids, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.createExam(token, title, subject, duration, marks, negative, ids, published)
                            message = "Exam saved successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not save exam." }
                        loading = false
                    }
                },
                onUpdate = { id, title, subject, duration, marks, negative, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.updateExam(token, id, title, subject, duration, marks, negative, published)
                            message = "Exam updated successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not update exam." }
                        loading = false
                    }
                },
                onDelete = { id ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.deleteExam(token, id)
                            message = "Exam deleted."
                        } catch (e: Exception) { message = e.message ?: "Could not delete exam; student attempts may exist." }
                        loading = false
                    }
                })
        } else if (signedIn && role == "student" && showMockTests) {
            MockTestsScreen(exams = mockExams, onBack = { showMockTests = false }, loading = loading, message = message, onStart = { examId ->
                scope.launch { loading = true; try { val token = SecureSession.load(context)?.optString("access_token").orEmpty(); activeExam = AuthApi.startExam(token, examId); SecureSession.saveActive(context, activeExam!!) } catch(e: Exception) { message = e.message ?: "Could not start test." }; loading = false }
            })
        } else if (signedIn && role == "admin" && showSubjectManager) {
            SubjectManagementScreen(subjects = subjects, onBack = { showSubjectManager = false },
                loading = loading, message = message, onAdd = { subjectName, description, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.addSubject(token, subjectName, description, published)
                            subjects = AuthApi.getSubjects(token)
                            message = "Subject added successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not add subject." }
                        loading = false
                    }
                }, onEdit = { id, subjectName, description, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.updateSubject(token, id, subjectName, description, published)
                            subjects = AuthApi.getSubjects(token)
                            message = "Subject updated successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not update subject." }
                        loading = false
                    }
                }, onDelete = { id ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.deleteSubject(token, id)
                            subjects = AuthApi.getSubjects(token)
                            message = "Subject deleted."
                        } catch (e: Exception) { message = e.message ?: "Could not delete subject." }
                        loading = false
                    }
                })
        } else if (signedIn && role == "student" && showSubjectStudy) {
            SubjectStudyScreen(subjects = subjects, questions = practiceQuestions,
                onBack = { showSubjectStudy = false }, onSelect = { subjectName ->
                    val filtered = org.json.JSONArray()
                    for (i in 0 until practiceQuestions.length()) {
                        val q = practiceQuestions.optJSONObject(i) ?: continue
                        if (q.optString("subject").equals(subjectName, ignoreCase = true)) filtered.put(q)
                    }
                    practiceQuestions = filtered
                    showSubjectStudy = false
                    showPractice = true
                })
        } else if (signedIn && role == "admin" && showQuestionBank) {
            QuestionBankScreen(
                token = SecureSession.load(context)?.optString("access_token").orEmpty(),
                onBack = { showQuestionBank = false },
                onSave = { subject, topic, question, options, correct, explanation, difficulty, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            check(token.isNotBlank()) { "Session expired. Please sign in again." }
                            AuthApi.addQuestion(token, subject, topic, question, options, correct, explanation, difficulty, published)
                            questionSaved = true
                            message = "Question saved successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not save question." }
                        loading = false
                    }
                },
                onUpdate = { id, subject, topic, question, published ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.updateQuestion(token, id, subject, topic, question, published)
                            message = "Question updated successfully."
                        } catch (e: Exception) { message = e.message ?: "Could not update question." }
                        loading = false
                    }
                },
                onDelete = { id ->
                    scope.launch {
                        loading = true
                        try {
                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                            AuthApi.deleteQuestion(token, id)
                            message = "Question deleted."
                        } catch (e: Exception) { message = e.message ?: "Could not delete question." }
                        loading = false
                    }
                },
                loading = loading, message = message, saved = questionSaved,
                onClearMessage = { message = ""; questionSaved = false }
            )
        } else if (signedIn) {
            Scaffold(containerColor = Canvas) { padding ->
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Image(painter = painterResource(id = R.drawable.ic_launcher_legacy),
                                contentDescription = "MLT Exam logo", modifier = Modifier.size(44.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("MLT EXAM", color = Purple, fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 2.sp, fontSize = 16.sp)
                                Text(if (role == "admin") "ADMIN CONSOLE" else "STUDENT LEARNING", color = Muted,
                                    fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(color = Color(0xFFECE7FF), shape = RoundedCornerShape(50)) {
                            Text(if (role == "admin") "ADMIN" else "STUDENT", color = Purple,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = Purple,
                        shadowElevation = 7.dp
                    ) {
                        Box(
                            Modifier.background(Brush.linearGradient(
                                listOf(Color(0xFF4C1D95), Color(0xFF7657E8), Color(0xFF9B7BFF))
                            )).padding(22.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                                    Text(if (role == "admin") "✦ ADMIN WORKSPACE" else "✦ YOUR MLT PREP JOURNEY",
                                        color = Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                }
                                Text("Hello, " + accountName.ifBlank { accountEmail.substringBefore("@").ifBlank { "Learner" } } + " 👋",
                                    color = Color.White, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold)
                                Text(if (role == "admin") "Everything in control." else "Learn today. Lead tomorrow. ✨",
                                    color = Color.White.copy(alpha = 0.96f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(if (role == "admin") "Manage question banks, publish exams and track student progress."
                                    else "Practice smarter, take mock tests and track your progress in one place.",
                                    color = Color(0xFFF0EAFF), fontSize = 13.sp, lineHeight = 19.sp)
                                Text(accountEmail, color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp)
                            }
                        }
                    }

                    // A personal note from the app owner, with the portrait beside the message.
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 3.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LinkedProfilePhoto(Modifier.size(88.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text("A MESSAGE FROM THE FOUNDER", color = Purple,
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp)
                                Text("Dream Big. Stay Consistent.",
                                    color = Ink, fontSize = 16.sp, lineHeight = 20.sp,
                                    fontWeight = FontWeight.ExtraBold)
                                Text("Believe in yourself, keep learning and never give up. Every question takes you one step closer to your dream.",
                                    color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                Text("— Team MLT Exam", color = Purple,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (message.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFFFE8E6),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(message, color = Color(0xFF9B1C1C), fontSize = 12.sp,
                                    modifier = Modifier.weight(1f))
                                TextButton(onClick = { message = "" }) {
                                    Text("DISMISS", color = Color(0xFF9B1C1C), fontSize = 10.sp)
                                }
                            }
                        }
                    }

                    if (role == "admin") {
                        Text("ADMINISTRATION", color = Muted, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        FeatureTile("Manage Subjects", "Add subjects and organize the study library", "OPEN", "🔬", onClick = {
                            scope.launch {
                                loading = true; message = ""
                                try {
                                    val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                                    subjects = AuthApi.getSubjects(token)
                                    showSubjectManager = true
                                } catch (e: Exception) { message = e.message ?: "Could not load subjects." }
                                loading = false
                            }
                        })
                        FeatureTile("Question Bank", "Add and organize MLT questions", "OPEN", "📚", onClick = { showQuestionBank = true; message = ""; questionSaved = false })
                        FeatureTile("Exam Manager", "Create tests and configure exam settings", "OPEN", "📝", onClick = { showExamManager = true; message = "" })
                        FeatureTile("Bulk Question Import", "Import MCQs from CSV / Excel-exported CSV", "OPEN", "📥", onClick = { showBulkImport = true; message = "" })
                        FeatureTile("Student Results", "Review attempts and performance", "OPEN", "📊", onClick = {
                            scope.launch {
                                loading = true; message = ""
                                try {
                                    val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                                    adminResults = AuthApi.adminResults(token)
                                    showAdminResults = true
                                } catch (e: Exception) { message = e.message ?: "Could not load student results." }
                                loading = false
                            }
                        })
                        FeatureTile("Performance Analysis", "Overall accuracy and student performance", "OPEN", "📈", onClick = {
                            scope.launch { loading = true; message = ""; try { val token = SecureSession.load(context)?.optString("access_token").orEmpty(); adminResults = AuthApi.adminResults(token); showPerformance = true } catch(e: Exception) { message = e.message ?: "Could not load analytics." }; loading = false }
                        })
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("YOUR LEARNING SPACE", color = Muted, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                            Text("Build your skills", color = Purple, fontSize = 11.sp)
                        }
                        FeatureTile("Study by Subject", "Choose Hematology, Biochemistry, Microbiology and more", "OPEN", "🧬", onClick = {
                            scope.launch {
                                loading = true; message = ""
                                try {
                                    val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                                    subjects = AuthApi.getSubjects(token)
                                    practiceQuestions = AuthApi.getQuestions(token)
                                    showSubjectStudy = true
                                } catch (e: Exception) { message = e.message ?: "Could not load study subjects." }
                                loading = false
                            }
                        })
                        FeatureTile("Practice MCQs", "Topic-wise questions for daily practice", "OPEN", "🎯", onClick = {
                            scope.launch {
                                loading = true
                                try {
                                    val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                                    practiceQuestions = AuthApi.getQuestions(token)
                                    showPractice = true
                                } catch (e: Exception) { message = e.message ?: "Could not load questions." }
                                loading = false
                            }
                        })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f)) {
                                FeatureTile("Mock Tests", "Full-length exam practice", "OPEN", "⏱️", onClick = {
                                    scope.launch { loading = true; message = ""; try { val token = SecureSession.load(context)?.optString("access_token").orEmpty(); mockExams = AuthApi.publishedExams(token); showMockTests = true } catch(e: Exception) { message = e.message ?: "Could not load mock tests." }; loading = false }
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                FeatureTile("My Results", "Scores and answer review", "OPEN", "📈", onClick = {
                                    scope.launch {
                                        loading = true; message = ""
                                        try {
                                            val token = SecureSession.load(context)?.optString("access_token").orEmpty()
                                            myResults = AuthApi.myResults(token)
                                            showMyResults = true
                                        } catch (e: Exception) { message = e.message ?: "Could not load results." }
                                        loading = false
                                    }
                                })
                            }
                        }
                        FeatureTile("Explore Subjects", "Hematology • Biochemistry • Microbiology", "COMING SOON", "🔬")
                    }

                    Surface(color = Color.White, shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("ACCOUNT", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(accountEmail, color = Ink, fontSize = 13.sp)
                                Text("Your account is securely signed in", color = Muted, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                SecureSession.clear(context)
                                SecureSession.clearActive(context)
                                activeExam = null
                                signedIn = false
                                password = ""
                                message = "Signed out."
                            }) { Text("Sign Out", color = Purple, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    Text("MLT EXAM • Learn. Practice. Improve.", color = Muted,
                        modifier = Modifier.fillMaxWidth(), fontSize = 11.sp)
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFFECE7FF), Canvas, Color.White))
            ).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(color = Color(0xFF5B35C8), shape = RoundedCornerShape(28.dp), shadowElevation = 8.dp) {
                        Image(painter = painterResource(id = R.drawable.ic_launcher_legacy),
                            contentDescription = "MLT Exam logo", modifier = Modifier.size(104.dp).padding(10.dp))
                    }
                    Text("MLT EXAM", color = Color(0xFF5B35C8), fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.5.sp, fontSize = 19.sp)
                    Text("YOUR CAREER. YOUR NEXT LEVEL.", color = Muted, fontWeight = FontWeight.Bold,
                        fontSize = 9.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(6.dp))
                    Surface(color = Color.White.copy(alpha = 0.84f), shape = RoundedCornerShape(18.dp)) {
                        Text("Hello, " + if (signup) name.trim().ifBlank { "future Lab Professional" } else "future Lab Professional",
                            color = Purple, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(if (signup) "Create your account" else "Welcome back", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text(if (signup) "Start your exam preparation." else "Sign in and continue your preparation.", color = Muted, fontSize = 13.sp)
                    Surface(color = Color.White, shape = RoundedCornerShape(26.dp), shadowElevation = 5.dp) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (signup) OutlinedTextField(name, { name = it }, label = { Text("Full name") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(email, { email = it }, label = { Text("Email address") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(password, { password = it }, label = { Text("Password") },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                visualTransformation = PasswordVisualTransformation())
                            if (!signup) TextButton(onClick = {
                                if (!email.contains("@")) message = "Enter your email address first."
                                else scope.launch {
                                    loading = true
                                    try { AuthApi.recover(email); message = "If the email is registered, reset instructions have been sent." }
                                    catch (e: Exception) { message = e.message ?: "Could not send reset email." }
                                    loading = false
                                }
                            }, enabled = !loading, modifier = Modifier.align(Alignment.End)) { Text("Forgot password?") }
                            if (message.isNotBlank()) Text(message, color = if (message.contains("sent") || message.contains("verify")) Purple else Color(0xFFB3261E), fontSize = 13.sp)
                            Button(onClick = {
                                message = ""
                                when {
                                    signup && name.trim().length < 2 -> message = "Enter your full name."
                                    !email.contains("@") || !email.contains(".") -> message = "Enter a valid email."
                                    password.length < 6 -> message = "Password must be at least 6 characters."
                                    else -> scope.launch {
                                        loading = true
                                        try {
                                            if (signup) {
                                                val created = AuthApi.signup(name, email, password, context)
                                                if (created) {
                                                    val access = SecureSession.load(context)?.optString("access_token").orEmpty()
                                                    accountEmail = email.trim()
                                                    role = AuthApi.role(access)
                                                    accountName = name.trim()
                                                    signedIn = true
                                                } else {
                                                    signup = false
                                                    message = "Account created. Verify your email, then sign in."
                                                }
                                            } else {
                                                val access = AuthApi.login(email, password, context)
                                                accountEmail = email.trim()
                                                role = AuthApi.role(access)
                                                accountName = try { AuthApi.profileName(access) } catch (_: Exception) { "" }
                                                signedIn = true
                                            }
                                        } catch (e: Exception) { message = e.message ?: "Something went wrong." }
                                        loading = false
                                    }
                                }
                            }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(14.dp)) {
                                if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text(if (signup) "Create Student Account" else "Sign In")
                            }
                            TextButton(onClick = { signup = !signup; message = "" }, enabled = !loading,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(if (signup) "Already registered? Sign in" else "New student? Create account")
                            }
                        }
                    }
                    Text("Secure student access • Admin role assigned separately", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}
