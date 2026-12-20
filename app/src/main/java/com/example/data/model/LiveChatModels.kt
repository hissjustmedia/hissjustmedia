package com.example.data.model

enum class LiveChatMode {
    NONE,
    ACTIVE,
    REPLAY
}

enum class LiveChatFilter(val labelAz: String, val subtitleAz: String) {
    TOP(
        labelAz = "Ən yaxşı mesajlar",
        subtitleAz = "Potensial spam silinmiş mesajların əksəriyyətini göstərsin"
    ),
    ALL(
        labelAz = "Bütün mesajlar",
        subtitleAz = "Potensial spam daxil olmaqla hər bir mesaj göstərilsin"
    )
}

data class LiveChatMessage(
    val id: String,
    val authorName: String,
    val authorAvatarUrl: String,
    val authorChannelId: String = "",
    val text: String,
    val timestampText: String = "",
    val timestampMs: Long = 0L,
    val isVerified: Boolean = false,
    val isOwner: Boolean = false,
    val isModerator: Boolean = false,
    val isMember: Boolean = false,
    val badgeText: String = ""
)

data class LiveChatAvailability(
    val mode: LiveChatMode = LiveChatMode.NONE,
    val activeLiveChatId: String? = null,
    val initialContinuation: String? = null,
    val topContinuation: String? = null,
    val allContinuation: String? = null,
    val sendMessageParams: String? = null,
    val isReplay: Boolean = false
)

data class LiveChatPageResult(
    val messages: List<LiveChatMessage>,
    val nextContinuation: String? = null,
    val nextPageToken: String? = null,
    val pollingIntervalMs: Long = 4000L,
    val sendMessageParams: String? = null,
    val topContinuation: String? = null,
    val allContinuation: String? = null,
    val isEnded: Boolean = false
)

data class LiveChatUiState(
    val videoId: String = "",
    val mode: LiveChatMode = LiveChatMode.NONE,
    val isCheckingAvailability: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isSending: Boolean = false,
    val messages: List<LiveChatMessage> = emptyList(),
    val filter: LiveChatFilter = LiveChatFilter.TOP,
    val hasFilterSwitch: Boolean = false,
    val canSendMessages: Boolean = false,
    val errorMessage: String? = null,
    val sendError: String? = null,
    val sendSuccessNonce: Long = 0L
) {
    val isAvailable: Boolean
        get() = mode != LiveChatMode.NONE

    val isReplay: Boolean
        get() = mode == LiveChatMode.REPLAY

    val titleAz: String
        get() = if (mode == LiveChatMode.REPLAY) "Canlı söhbətin oxudulması" else "Canlı söhbət"

    val previewSubtitleAz: String
        get() = if (mode == LiveChatMode.REPLAY) {
            "Canlı yayımlandığı zaman digərlərinin bu video haqqında dediklərinə baxın."
        } else {
            "Canlı yayım zamanı mesajlara real vaxtda baxın."
        }
}
