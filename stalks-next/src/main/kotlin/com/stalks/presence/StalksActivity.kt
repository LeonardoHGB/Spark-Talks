package com.stalks.presence

import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smack.packet.ExtensionElement
import org.jivesoftware.smack.packet.XmlEnvironment
import org.jivesoftware.smack.provider.ExtensionElementProvider
import org.jivesoftware.smack.provider.ProviderManager
import org.jivesoftware.smack.util.XmlStringBuilder
import org.jivesoftware.smack.xml.XmlPullParser
import org.jivesoftware.smackx.pep.PepEventListener
import org.jivesoftware.smackx.pep.PepManager
import org.jivesoftware.smackx.pubsub.PayloadItem
import org.jxmpp.JxmppContext
import java.util.Objects

/**
 * Rich presence do STalks ("Jogando Valorant", "Em reunião — Zoom", "Ouvindo Artista - Música"),
 * compartilhada entre clientes via PEP (XEP-0163) — o mesmo transporte do User Tune do Spotify.
 * Porte fiel do `STalksActivity` do Spark, acrescido do [Kind.LISTENING] para o Spotify.
 *
 * Payload: `<activity xmlns="urn:stalks:activity"><playing>Valorant</playing></activity>`; um
 * `<activity/>` vazio limpa a atividade. Clientes antigos que não conhecem `listening` recebem o
 * elemento vazio (degrada graciosamente).
 */
class StalksActivity(val kind: Kind?, val app: String?) : ExtensionElement {

    enum class Kind(val tag: String) {
        PLAYING("playing"),
        MEETING("meeting"),
        LISTENING("listening");

        companion object {
            fun fromTag(tag: String): Kind? = entries.firstOrNull { it.tag == tag }
        }
    }

    val isEmpty: Boolean get() = kind == null || app.isNullOrBlank()

    /** Texto de exibição, ou null quando vazio. */
    fun display(): String? = when {
        isEmpty -> null
        kind == Kind.MEETING -> "Em reunião — $app"
        kind == Kind.LISTENING -> "Ouvindo $app"
        else -> "Jogando $app"
    }

    override fun getNamespace(): String = NAMESPACE
    override fun getElementName(): String = ELEMENT

    override fun toXML(xmlEnvironment: XmlEnvironment?): XmlStringBuilder {
        val xml = XmlStringBuilder(this)
        if (isEmpty) return xml.closeEmptyElement()
        xml.rightAngleBracket()
        xml.element(kind!!.tag, app)
        return xml.closeElement(elementName)
    }

    override fun equals(other: Any?): Boolean =
        other is StalksActivity && kind == other.kind && app == other.app

    override fun hashCode(): Int = Objects.hash(kind, app)

    override fun toString(): String =
        if (isEmpty) "StalksActivity[empty]" else "StalksActivity[$kind $app]"

    class Provider : ExtensionElementProvider<StalksActivity>() {
        override fun parse(
            parser: XmlPullParser,
            initialDepth: Int,
            xmlEnvironment: XmlEnvironment?,
            jxmppContext: JxmppContext?,
        ): StalksActivity {
            var kind: Kind? = null
            var app: String? = null
            while (true) {
                val event = parser.next()
                if (event == XmlPullParser.Event.START_ELEMENT) {
                    val parsed = Kind.fromTag(parser.name)
                    if (parsed != null) {
                        kind = parsed
                        app = parser.nextText()
                    }
                } else if (event == XmlPullParser.Event.END_ELEMENT && parser.depth == initialDepth) {
                    break
                }
            }
            return if (kind == null || app.isNullOrBlank()) EMPTY else StalksActivity(kind, app.trim())
        }
    }

    companion object {
        const val NAMESPACE = "urn:stalks:activity"
        const val ELEMENT = "activity"

        /** Publicada para sinalizar "sem atividade". */
        val EMPTY = StalksActivity(null, null)

        @Volatile
        private var providerRegistered = false

        /** Registra o provider de parsing (idempotente); chamar antes de receber qualquer atividade. */
        fun registerProvider() {
            if (providerRegistered) return
            ProviderManager.addExtensionProvider(ELEMENT, NAMESPACE, Provider())
            providerRegistered = true
        }

        /** Publica a atividade atual deste cliente (ou [EMPTY] para limpar). */
        fun publish(connection: XMPPConnection, activity: StalksActivity) {
            PepManager.getInstanceFor(connection).publish(NAMESPACE, PayloadItem(activity))
        }

        /** Assina as atividades dos contatos; o listener recebe [EMPTY] ao limpar. */
        fun addListener(connection: XMPPConnection, listener: PepEventListener<StalksActivity>): Boolean =
            PepManager.getInstanceFor(connection)
                .addPepEventListener(NAMESPACE, StalksActivity::class.java, listener)
    }
}
