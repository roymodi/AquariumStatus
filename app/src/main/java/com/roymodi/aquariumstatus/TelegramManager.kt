package com.roymodi.aquariumstatus

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class TelegramChatChoice(val id: Long, val title: String)

data class TelegramUiState(
    val message: String = "Telegram is not connected.",
    val connected: Boolean = false,
    val qrLink: String? = null,
    val chats: List<TelegramChatChoice> = emptyList(),
    val selectedChatId: Long? = null,
    val needsPassword: Boolean = false,
    val error: String? = null
)

/**
 * Read-only Telegram personal-account client. It never sends commands to the aquarium bot.
 * The Telegram session database is encrypted with a random key protected by Android Keystore.
 */
class TelegramManager(
    context: Context,
    private val onState: (TelegramUiState) -> Unit,
    private val onTextMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs = appContext.getSharedPreferences("telegram_connection", Context.MODE_PRIVATE)
    private var client: Client? = null
    private var currentState = TelegramUiState()
    private var selectedChatId: Long? = null
    private val chats = linkedMapOf<Long, TelegramChatChoice>()
    private var qrRequested = false

    fun savedCredentials(): Pair<String, String>? {
        val id = readSecret("api_id") ?: return null
        val hash = readSecret("api_hash") ?: return null
        return id to hash
    }

    fun reconnectSaved() {
        val credentials = savedCredentials()
        if (credentials == null) return
        val id = credentials.first.toIntOrNull() ?: return
        connect(id, credentials.second)
    }

    fun connect(apiId: Int, apiHash: String) {
        if (apiId <= 0 || apiHash.isBlank()) {
            publish(currentState.copy(error = "Enter a valid api_id and api_hash from my.telegram.org."))
            return
        }
        if (client != null) return

        try {
            saveSecret("api_id", apiId.toString())
            saveSecret("api_hash", apiHash)
            System.loadLibrary("tdjni")
            Client.execute(TdApi.SetLogVerbosityLevel(1))
            publish(TelegramUiState(message = "Starting secure Telegram connection…"))
            client = Client.create(
                { update ->
                    if (update is TdApi.Update) {
                        mainHandler.post { handleUpdate(update) }
                    }
                },
                { error ->
                    mainHandler.post {
                        publish(currentState.copy(error = "Telegram update error: ${error.message ?: error.javaClass.simpleName}"))
                    }
                },
                { error ->
                    mainHandler.post {
                        publish(currentState.copy(error = "Telegram client error: ${error.message ?: error.javaClass.simpleName}"))
                    }
                }
            )

            val root = appContext.filesDir.resolve("telegram").absolutePath
            val files = appContext.filesDir.resolve("telegram-files").absolutePath
            val key = databaseKey()
            client?.send(
                TdApi.SetTdlibParameters(
                    false, root, files, key,
                    true, true, true, false,
                    apiId, apiHash, "en",
                    Build.MODEL ?: "Android",
                    Build.VERSION.RELEASE ?: "Android",
                    "AquariumStatus 0.2.0"
                )
            ) { result ->
                if (result is TdApi.Error) {
                    mainHandler.post {
                        publish(currentState.copy(error = "TDLib setup failed (${result.code}): ${result.message}"))
                    }
                }
            }
        } catch (error: Throwable) {
            client = null
            publish(currentState.copy(error = "Could not start Telegram: ${error.message ?: error.javaClass.simpleName}"))
        }
    }

    fun openTelegramChat(chatId: Long) {
        selectedChatId = chatId
        val title = chats[chatId]?.title ?: "Selected chat"
        publish(currentState.copy(selectedChatId = chatId, message = "Reading $title…"))
        client?.send(TdApi.OpenChat(chatId)) { }
        client?.send(TdApi.GetChatHistory(chatId, 0, 0, 50, false)) { result ->
            if (result is TdApi.Messages) {
                // TDLib returns newest first; replay oldest first so the latest status wins.
                result.messages.sortedBy { it.date }.forEach(::deliverMessage)
                mainHandler.post {
                    publish(currentState.copy(message = "Connected. Reading $title and waiting for new messages."))
                }
            } else if (result is TdApi.Error) {
                mainHandler.post {
                    publish(currentState.copy(error = "Could not load chat history: ${result.message}"))
                }
            }
        }
    }

    fun submitTwoStepPassword(password: String) {
        if (password.isBlank()) {
            publish(currentState.copy(error = "Enter your Telegram two-step verification password."))
            return
        }
        client?.send(TdApi.CheckAuthenticationPassword(password)) { result ->
            if (result is TdApi.Error) {
                mainHandler.post {
                    publish(currentState.copy(needsPassword = true, error = "Telegram rejected the password (${result.code}). Check it and try again."))
                }
            }
        }
    }

    fun logout() {
        client?.send(TdApi.LogOut()) { }
        client?.send(TdApi.Close()) { }
        client = null
        selectedChatId = null
        chats.clear()
        qrRequested = false
        publish(TelegramUiState(message = "Logged out of Telegram."))
    }

    private fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> handleAuthorization(update.authorizationState)
            is TdApi.UpdateNewChat -> addChat(update.chat)
            is TdApi.UpdateNewMessage -> {
                if (update.message.chatId == selectedChatId) deliverMessage(update.message)
            }
            is TdApi.UpdateChatTitle -> {
                val old = chats[update.chatId]
                if (old != null) {
                    chats[update.chatId] = old.copy(title = update.title)
                    publish(currentState.copy(chats = chats.values.toList()))
                }
            }
        }
    }

    private fun handleAuthorization(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters ->
                publish(currentState.copy(message = "Preparing Telegram session…"))
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                publish(currentState.copy(message = "Requesting QR login. No phone-number field is used."))
                requestQrCode()
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation ->
                publish(currentState.copy(
                    message = "Scan this QR code or open Telegram to approve this device.",
                    qrLink = state.link,
                    error = null
                ))
            is TdApi.AuthorizationStateReady -> {
                qrRequested = false
                publish(currentState.copy(
                    connected = true,
                    qrLink = null,
                    needsPassword = false,
                    message = "Telegram connected. Choose your aquarium bot conversation.",
                    error = null
                ))
                loadChats()
            }
            is TdApi.AuthorizationStateWaitCode ->
                publish(currentState.copy(message = "Telegram requested a login code. QR approval was not accepted; retry QR login.", error = "No phone number is entered or requested by this app."))
            is TdApi.AuthorizationStateWaitPassword ->
                publish(currentState.copy(message = "Enter your Telegram two-step verification password to finish QR login.", needsPassword = true, error = null))
            is TdApi.AuthorizationStateLoggingOut ->
                publish(currentState.copy(message = "Logging out of Telegram…"))
            is TdApi.AuthorizationStateClosing ->
                publish(currentState.copy(message = "Closing Telegram session…"))
            is TdApi.AuthorizationStateClosed ->
                publish(currentState.copy(message = "Telegram connection closed."))
        }
    }

    private fun requestQrCode() {
        if (qrRequested) return
        qrRequested = true
        client?.send(TdApi.RequestQrCodeAuthentication()) { result ->
            if (result is TdApi.Error) {
                mainHandler.post {
                    qrRequested = false
                    publish(currentState.copy(error = "QR login request failed (${result.code}): ${result.message}"))
                }
            }
        }
    }

    private fun loadChats() {
        client?.send(TdApi.LoadChats(null, 100)) {
            client?.send(TdApi.GetChats(null, 100)) { result ->
                when (result) {
                    is TdApi.Chats -> result.chatIds.forEach { id ->
                        client?.send(TdApi.GetChat(id)) { chatResult ->
                            if (chatResult is TdApi.Chat) {
                                mainHandler.post { addChat(chatResult) }
                            }
                        }
                    }
                    is TdApi.Error -> mainHandler.post {
                        publish(currentState.copy(error = "Could not load Telegram chats: ${result.message}"))
                    }
                }
            }
        }
    }

    private fun addChat(chat: TdApi.Chat) {
        chats[chat.id] = TelegramChatChoice(chat.id, chat.title)
        publish(currentState.copy(chats = chats.values.sortedBy { it.title.lowercase() }))
    }

    private fun deliverMessage(message: TdApi.Message) {
        val content = message.content
        if (content is TdApi.MessageText) {
            val text = content.text.text
            if (text.isNotBlank()) mainHandler.post { onTextMessage(text) }
        }
    }

    private fun publish(state: TelegramUiState) {
        currentState = state
        mainHandler.post { onState(state) }
    }

    private fun databaseKey(): ByteArray {
        val encrypted = prefs.getString("db_key_cipher", null)
        val iv = prefs.getString("db_key_iv", null)
        if (encrypted != null && iv != null) {
            return decrypt(Base64.decode(encrypted, Base64.NO_WRAP), Base64.decode(iv, Base64.NO_WRAP))
        }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val ciphertext = cipher.doFinal(raw)
        prefs.edit()
            .putString("db_key_cipher", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString("db_key_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        return raw
    }

    private fun saveSecret(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("${name}_cipher", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString("${name}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    private fun readSecret(name: String): String? {
        val ciphertext = prefs.getString("${name}_cipher", null) ?: return null
        val iv = prefs.getString("${name}_iv", null) ?: return null
        return runCatching {
            decrypt(Base64.decode(ciphertext, Base64.NO_WRAP), Base64.decode(iv, Base64.NO_WRAP))
                .toString(Charsets.UTF_8)
        }.getOrNull()
    }

    private fun decrypt(ciphertext: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "aquarium_status_tdlib_key"
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
