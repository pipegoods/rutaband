package co.rutaband.app.ui

import co.rutaband.band.BandLink.State
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStageTest {
    private fun stage(state: State? = null, missing: Int = 0, holds: Boolean = false, switch: Boolean = false, ended: Boolean = false) =
        homeStage(missing, state, holds, switch, ended)

    @Test fun `en reposo pide lo que falta`() {
        assertEquals(HomeStage.SETUP, stage(missing = 2, holds = true))
        assertEquals(HomeStage.BUSY, stage(holds = true))
        assertEquals(HomeStage.READY, stage())
        assertEquals(HomeStage.READY, stage(holds = true, switch = true))
        assertEquals(HomeStage.RETURN, stage(ended = true))
    }

    @Test fun `con la pulsera ya devuelta no insiste`() = assertEquals(HomeStage.BUSY, stage(ended = true, holds = true))

    @Test fun `en marcha explica quien ocupa la pulsera`() {
        assertEquals(HomeStage.BUSY, stage(State.Connecting, holds = true))
        assertEquals(HomeStage.CONNECTING, stage(State.Failed("x"), switch = true, holds = true))
        assertEquals(HomeStage.CONNECTING, stage(State.Installing(20)))
        assertEquals(HomeStage.CONNECTED, stage(State.Ready, holds = true))
        assertEquals(HomeStage.ERROR, stage(State.Failed("x", retry = false)))
    }
}
