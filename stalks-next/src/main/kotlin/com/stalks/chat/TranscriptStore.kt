package com.stalks.chat

import com.stalks.domain.ChatMessage
import com.stalks.settings.stalksHome
import org.jxmpp.jid.BareJid
import org.jxmpp.jid.impl.JidCreate
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.SignStyle
import java.time.temporal.ChronoField
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Persistência das transcrições de chat 1:1, **compatível com o formato XML da stack antiga**
 * (`ChatTranscripts`): um arquivo por-JID em `transcripts/`, com `<transcript><messages><message>…`.
 * Apontar [dir] para o `transcripts/` do Spark antigo importa o histórico existente.
 *
 * O nome do arquivo replica `JidUtils.jidAsFileName`: `jid.asUrlEncodedString().replace("%40","@") + ".xml"`.
 */
class TranscriptStore(private val dir: File = File(stalksHome(), "transcripts")) {

    /** Carrega o histórico persistido para um JID, resolvendo `own` contra o JID da conta local. */
    fun load(jid: BareJid, ownBareJid: BareJid): List<ChatMessage> {
        val file = fileFor(jid)
        if (!file.exists() || file.length() == 0L) return emptyList()
        return try {
            parse(file, jid, ownBareJid)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Grava a transcrição completa do JID (rewrite), no mesmo formato/indentação do Spark clássico. */
    fun save(jid: BareJid, ownBareJid: BareJid, messages: List<ChatMessage>) {
        val file = fileFor(jid)
        file.parentFile?.takeIf { !it.isDirectory }?.mkdirs()
        file.writeText(render(jid, ownBareJid, messages), Charsets.UTF_8)
    }

    private fun fileFor(jid: BareJid): File =
        File(dir, jid.asUrlEncodedString().replace("%40", "@") + ".xml")

    private fun render(jid: BareJid, ownBareJid: BareJid, messages: List<ChatMessage>): String {
        val one = " "; val two = "  "; val three = "   "
        val b = StringBuilder()
        b.append("<transcript>\n").append(one).append("<messages>\n")
        for (m in messages) {
            val from = if (m.own) ownBareJid else jid
            val to = if (m.own) jid else ownBareJid
            b.append(two).append("<message>\n")
            b.append(three).append("<to>").append(to).append("</to>\n")
            b.append(three).append("<from>").append(from).append("</from>\n")
            b.append(three).append("<body>").append(escapeXml(m.body)).append("</body>\n")
            b.append(three).append("<date>").append(FORMATTER.format(m.timestamp)).append("</date>\n")
            b.append(two).append("</message>\n")
        }
        b.append(one).append("</messages>\n").append("</transcript>")
        return b.toString()
    }

    private fun parse(file: File, jid: BareJid, ownBareJid: BareJid): List<ChatMessage> {
        val doc = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(file)
        val nodes = doc.getElementsByTagName("message")
        val own = ownBareJid.toString()
        val out = ArrayList<ChatMessage>(nodes.length)
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as org.w3c.dom.Element
            val fromStr = text(el, "from")
            val body = text(el, "body")
            val isOwn = fromStr.isNotEmpty() && bareOf(fromStr) == own
            val timestamp = parseDate(text(el, "date"))
            val author = if (isOwn) "Você" else localOf(fromStr, jid)
            out.add(ChatMessage(i.toString(), author, body, timestamp, isOwn))
        }
        return out
    }

    private fun text(el: org.w3c.dom.Element, tag: String): String {
        val list = el.getElementsByTagName(tag)
        return if (list.length > 0) list.item(0).textContent ?: "" else ""
    }

    private fun bareOf(jidString: String): String =
        (JidCreate.fromOrNull(jidString)?.asBareJid()?.toString()) ?: jidString

    private fun localOf(jidString: String, fallback: BareJid): String =
        JidCreate.fromOrNull(jidString)?.localpartOrNull?.toString() ?: fallback.localpartOrNull?.toString()
        ?: fallback.toString()

    private fun parseDate(raw: String): Instant = try {
        ZonedDateTime.parse(raw, FORMATTER).toInstant()
    } catch (e: Exception) {
        Instant.now()
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    companion object {
        private val FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss.")
            .appendValue(ChronoField.MILLI_OF_SECOND, 1, 3, SignStyle.NOT_NEGATIVE)
            .appendLiteral(' ')
            .appendPattern("z")
            .toFormatter(Locale.getDefault())
            .withZone(ZoneId.systemDefault())
    }
}
