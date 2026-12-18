package app.puriyum.core.ui.navigation

import app.puriyum.core.model.Source
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class RoutesTest {
    @Test
    fun `record route round trips through json`() {
        val json = Json.encodeToString(Record.serializer(), Record(phraseIndex = 3))
        assertThat(Json.decodeFromString(Record.serializer(), json)).isEqualTo(Record(3))
    }

    @Test
    fun `medicine check keeps its source`() {
        val route = MedicineCheck(phraseId = "p1", source = Source.BOARD)
        val json = Json.encodeToString(MedicineCheck.serializer(), route)
        assertThat(Json.decodeFromString(MedicineCheck.serializer(), json)).isEqualTo(route)
    }

    @Test
    fun `teach phrase allows a missing phrase id`() {
        val route = TeachPhrase(mode = TeachMode.NEW)
        val json = Json.encodeToString(TeachPhrase.serializer(), route)
        assertThat(Json.decodeFromString(TeachPhrase.serializer(), json).phraseId).isNull()
    }
}
