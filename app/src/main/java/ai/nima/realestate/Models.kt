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
    val brief: PropertyBrief = PropertyBrief(),
    val selectedFiles: List<Uri> = emptyList(),
    val drafts: List<Draft> = emptyList(),
    val history: List<SavedProject> = emptyList(),
    val properties: List<LandFile> = emptyList(),
    val clients: List<ClientFile> = emptyList(),
    val followUps: List<FollowUp> = emptyList(),
    val commandResult: String = "",
    val busy: Boolean = false,
    val onlineMode: Boolean = false,
    val message: String? = null
)

data class LandFile(
    val id: Long = System.currentTimeMillis(),
    val title: String = "",
    val district: String = "",
    val area: String = "",
    val price: String = "",
    val use: String = "",
    val deed: String = "",
    val owner: String = "",
    val phone: String = "",
    val description: String = "",
    val status: String = "فعال",
    val createdAt: Long = System.currentTimeMillis()
)

data class ClientFile(
    val id: Long = System.currentTimeMillis(),
    val name: String = "",
    val phone: String = "",
    val desiredDistrict: String = "",
    val budget: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class FollowUp(
    val id: Long = System.currentTimeMillis(),
    val clientId: Long = 0,
    val propertyId: Long = 0,
    val note: String = "",
    val dueAt: Long = System.currentTimeMillis(),
    val done: Boolean = false
)

data class SavedProject(
    val id: Long,
    val district: String,
    val createdAt: Long,
    val drafts: List<Draft>
)
