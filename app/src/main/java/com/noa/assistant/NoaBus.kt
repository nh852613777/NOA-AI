// language: Kotlin, file: NoaBus.kt, target: Android API 26+
// *StateBus nhẹ dùng SharedFlow để đẩy log/hội thoại từ Service về UI*
package com.noa.assistant

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object NoaBus {
    private val _logs = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val logs: SharedFlow<String> = _logs.asSharedFlow()

    private val _chat = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 32)
    val chat: SharedFlow<Pair<String, String>> = _chat.asSharedFlow()

    fun emitLog(msg: String) {
        _logs.tryEmit(msg)
    }

    fun emitChat(user: String, noa: String) {
        _chat.tryEmit(Pair(user, noa))
    }
}
