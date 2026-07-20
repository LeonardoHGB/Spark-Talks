package com.stalks.settings

import java.io.File
import java.util.Properties

/** Visão tipada das preferências de login persistidas (subconjunto do `LocalPreferences` antigo). */
data class LoginPreferences(
    val username: String = "",
    val server: String = "",
    val savePassword: Boolean = false,
    val autoLogin: Boolean = false,
) {
    /** JID bare montado a partir de usuário + servidor (chave sob a qual a senha é guardada). */
    fun bareJid(): String = "$username@$server"
}

/**
 * Armazenamento de preferências persistidas. Papel do `SettingsManager`/`LocalPreferences` da stack antiga,
 * mas injetável (sem singleton estático). Senhas são cifradas com o [Encryptor] portado — o mesmo esquema
 * de nomes/valores do Spark clássico (`"password" + encrypt(jid)` ⇒ `encrypt(senha)`), então importam.
 */
interface PreferencesStore {
    fun loadLogin(): LoginPreferences
    /** Persiste os campos de login e, se [LoginPreferences.savePassword], a senha cifrada (senão a remove). */
    fun saveLogin(prefs: LoginPreferences, password: String?)
    /** Senha salva (decifrada) para o JID bare, ou `null` se não houver. */
    fun loadPassword(bareJid: String): String?

    fun getString(key: String, default: String = ""): String
    fun setString(key: String, value: String)
    fun getBoolean(key: String, default: Boolean = false): Boolean
    fun setBoolean(key: String, value: Boolean)
    fun save()
}

/**
 * Impl baseada em `java.util.Properties` gravada em `stalks.properties` no home do usuário — mesmo formato
 * (`props.store`) do `spark.properties` antigo. Apontar [file] para um `spark.properties` existente importa
 * a conta e a senha salvas (desde que a `local.key` correspondente esteja acessível ao [encryptor]).
 */
class PropertiesPreferencesStore(
    private val file: File = File(stalksHome(), "stalks.properties"),
    private val encryptor: Encryptor = Encryptor(),
) : PreferencesStore {

    private val props = Properties().apply {
        if (file.exists() && file.isFile) {
            file.inputStream().use { load(it) }
        }
    }

    override fun loadLogin(): LoginPreferences = LoginPreferences(
        username = getString("username"),
        server = getString("server"),
        savePassword = getBoolean("passwordSaved"),
        autoLogin = getBoolean("autoLoginEnabled"),
    )

    override fun saveLogin(prefs: LoginPreferences, password: String?) {
        setString("username", prefs.username)
        setString("server", prefs.server)
        setBoolean("passwordSaved", prefs.savePassword)
        setBoolean("autoLoginEnabled", prefs.autoLogin)
        if (prefs.savePassword && !password.isNullOrEmpty()) {
            setPasswordForUser(prefs.bareJid(), password)
        } else {
            removePasswordForUser(prefs.bareJid())
        }
        save()
    }

    override fun loadPassword(bareJid: String): String? {
        val stored = getString(passwordKey(bareJid))
        return if (stored.isBlank()) null else encryptor.decrypt(stored)
    }

    override fun getString(key: String, default: String): String = props.getProperty(key, default)

    override fun setString(key: String, value: String) {
        props.setProperty(key, value)
    }

    override fun getBoolean(key: String, default: Boolean): Boolean =
        props.getProperty(key)?.toBooleanStrictOrNull() ?: default

    override fun setBoolean(key: String, value: Boolean) {
        props.setProperty(key, value.toString())
    }

    override fun save() {
        file.parentFile?.takeIf { !it.isDirectory }?.mkdirs()
        file.outputStream().use { props.store(it, "STalks Settings") }
    }

    /** Chave de propriedade sob a qual a senha do JID é guardada — esquema do `LocalPreferences` antigo. */
    private fun passwordKey(bareJid: String): String = "password" + encryptor.encrypt(bareJid)

    private fun setPasswordForUser(bareJid: String, password: String) {
        val encrypted = encryptor.encrypt(password) ?: return
        props.setProperty(passwordKey(bareJid), encrypted)
    }

    private fun removePasswordForUser(bareJid: String) {
        props.remove(passwordKey(bareJid))
    }
}
