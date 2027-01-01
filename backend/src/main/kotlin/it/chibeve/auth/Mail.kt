package it.chibeve.auth

import jakarta.mail.Message
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Properties

internal class Mail(
    val email: String,
    val purpose: String,
    val token: String,
)

internal fun interface Delivery {
    fun send(message: Mail)
}

internal fun mailDelivery(
    origin: String,
    env: Map<String, String> = System.getenv(),
): Delivery {
    val local = Regex("""http://localhost(:[0-9]+)?""").matches(origin)
    require(local || Regex("""https://[a-zA-Z0-9.-]+(:[0-9]+)?""").matches(origin)) { "Invalid PUBLIC_ORIGIN" }
    val from = if (local) "noreply@chibeve.test" else env.getValue("MAIL_FROM")
    val provider = if (local) null else env.getValue("RESEND_API_KEY").also { require(it.isNotBlank()) }
    val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    return Delivery { mail ->
        val verify = mail.purpose == "verify"
        val subject = if (verify) "Conferma la tua email" else "Reimposta la password"
        val duration = if (verify) "60 minuti" else "20 minuti"
        val link = "$origin/#${mail.purpose}=${mail.token}"
        val text = "$subject per Chi beve?\n\n$link\n\nIl link vale $duration. Se non hai fatto questa richiesta, ignora il messaggio."
        if (provider == null) {
            val settings =
                Properties().apply {
                    setProperty("mail.smtp.host", env.getValue("SMTP_HOST"))
                    setProperty("mail.smtp.port", env.getValue("SMTP_PORT"))
                    setProperty("mail.smtp.connectiontimeout", "5000")
                    setProperty("mail.smtp.timeout", "5000")
                    setProperty("mail.smtp.writetimeout", "5000")
                }
            val message =
                MimeMessage(Session.getInstance(settings)).apply {
                    setFrom(InternetAddress(from))
                    setRecipient(Message.RecipientType.TO, InternetAddress(mail.email))
                    setSubject(subject, "UTF-8")
                    setText(text, "UTF-8")
                }
            Transport.send(message)
        } else {
            val body = Json.encodeToString(mapOf("from" to from, "to" to mail.email, "subject" to subject, "text" to text))
            val request =
                HttpRequest
                    .newBuilder(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer $provider")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build()
            check(http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() in 200..299)
        }
    }
}
