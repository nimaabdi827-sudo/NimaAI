package ai.nima.realestate
import org.junit.Assert.*
import org.junit.Test

class ContentEngineTest {
    @Test fun draftsHaveIndependentApprovalIdsAndDoNotInventMissingFeatures() {
        val drafts = ContentEngine().generate("یک پست بساز", PropertyBrief(district = "لاهیجان", area = "۵۰۰"))
        assertEquals(5, drafts.size)
        assertEquals(5, drafts.map { it.id }.distinct().size)
        assertEquals(ContentType.values().toSet(), drafts.map { it.type }.toSet())
        assertTrue(drafts.none { it.approved })
        assertFalse(drafts.any { it.body.contains("نور عالی") })
        assertTrue(drafts.first().body.contains("لاهیجان"))
    }
}
