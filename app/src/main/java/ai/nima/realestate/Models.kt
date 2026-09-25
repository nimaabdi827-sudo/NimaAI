package ai.nima.realestate

import android.net.Uri

enum class ContentType(val fa: String) {
    LISTING("متن آگهی"), POST("پست"), STORY("استوری"), REEL("ریلز"), FLOW("پرامپت Flow")
}

data class PropertyBrief(
    val district: String = "",
    val area: String = "",
    val rooms: String = "",
    val price: String = "",
    val highlights: String = "",
    val tone: String = "لوکس و قابل اعتماد"
)

data class Draft(
    val id: Long = System.currentTimeMillis(),
    val type: ContentType,
    val title: String,
    val body: String,
    val approved: Boolean = false
)

data class UiState(
    val command: String = "",
    val researchQuery: String = "",
    val researchAnswer: String = "",
    val researchBusy: Boolean = false,
    val brief: PropertyBrief = PropertyBrief(),
    val selectedFiles: List<Uri> = emptyList(),
    val drafts: List<Draft> = emptyList(),
    val history: List<SavedProject> = emptyList(),
    val busy: Boolean = false,
    val onlineMode: Boolean = false,
    val message: String? = null
)

data class SavedProject(
    val id: Long,
    val district: String,
    val createdAt: Long,
    val drafts: List<Draft>
)
