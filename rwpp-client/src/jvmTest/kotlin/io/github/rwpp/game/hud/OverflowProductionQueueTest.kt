package io.github.rwpp.game.hud

import com.corrodinggames.rts.game.units.actions.ActionId
import io.github.rwpp.game.hud.OverflowProductionQueue.Admission
import io.github.rwpp.game.hud.OverflowProductionQueue.AdmissionInput
import io.github.rwpp.game.hud.OverflowProductionQueue.canEnqueue
import io.github.rwpp.game.hud.OverflowProductionQueue.classify
import io.github.rwpp.game.hud.ProductionQueueCapacityProbe.adjust
import io.github.rwpp.game.hud.ProductionQueueCapacityProbe.withProjectedQueue
import io.github.rwpp.game.hud.productionQueueSlotAvailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OverflowProductionQueueTest {
    private fun input(
        unlocked: Boolean = true,
        built: Boolean = true,
        speed: Boolean = true,
        transport: Boolean = false,
        cap: Boolean = false,
        affordable: Boolean = false,
        onlyResource: Boolean = false,
    ) = AdmissionInput(
        unlocked = unlocked,
        builtAndNotTransported = built,
        factorySpeedPositive = speed,
        overTransportCapacity = transport,
        unitCapReached = cap,
        affordable = affordable,
        onlyResourceShortage = onlyResource,
    )

    @Test
    fun resourceShortageDeferredAndTransientGatesWaitInsteadOfDropping() {
        assertEquals(Admission.Resources, classify(input(onlyResource = true)))
        assertEquals(Admission.Waiting, classify(input(onlyResource = true, transport = true)))
        assertEquals(Admission.Waiting, classify(input(onlyResource = true, cap = true)))
        assertEquals(Admission.Waiting, classify(input(transport = true, affordable = true)))
        assertEquals(Admission.Waiting, classify(input(cap = true, affordable = true)))
        assertEquals(Admission.Waiting, classify(input(built = false, affordable = true)))
        assertEquals(Admission.Waiting, classify(input(speed = false, affordable = true)))
    }

    @Test
    fun readyAndPermanentFailuresAreDistinguished() {
        assertEquals(Admission.Ready, classify(input(affordable = true)))
        assertEquals(Admission.Waiting, classify(input(affordable = true, transport = true)))
        assertEquals(Admission.Blocked, classify(input(unlocked = false, onlyResource = true)))
        assertEquals(Admission.Blocked, classify(input()))
    }

    @Test
    fun enhancedProductionKeepsAffordableAndTemporarilyHeldOrdersLocal() {
        assertTrue(canEnqueue(Admission.Ready, enhancedProduction = true))
        assertTrue(canEnqueue(Admission.Waiting, enhancedProduction = true))
        assertFalse(canEnqueue(Admission.Blocked, enhancedProduction = true))
        assertFalse(canEnqueue(Admission.Ready, enhancedProduction = false))
        assertFalse(canEnqueue(Admission.Waiting, enhancedProduction = false))
        assertTrue(canEnqueue(Admission.Resources, enhancedProduction = false))
    }

    @Test
    fun cappedSpecialBuildingsCountLocalReservationsTowardsTheirStockLimit() {
        // Native cap is 4 nukes; one built/queued plus two local reservations leaves one slot.
        assertTrue(productionQueueSlotAvailable(nativeQueued = 1, reserved = 2) { it < 4 })
        assertFalse(productionQueueSlotAvailable(nativeQueued = 1, reserved = 3) { it < 4 })
        // Anti-nuke cap is 12, so eleven reserved orders still leave one slot.
        assertTrue(productionQueueSlotAvailable(nativeQueued = 0, reserved = 11) { it < 12 })
        assertFalse(productionQueueSlotAvailable(nativeQueued = 0, reserved = 12) { it < 12 })
    }

    @Test
    fun capacityProjectionOnlyChangesTheMatchingActionAndRestoresAfterwards() {
        val nuke = ActionId.getOrCreate("test-build-nuke")
        val other = ActionId.getOrCreate("test-other")

        assertEquals(5, withProjectedQueue(nuke, 3) { adjust(nuke, 2) })
        assertEquals(2, withProjectedQueue(nuke, 3) { adjust(other, 2) })
        assertEquals(2, adjust(nuke, 2))
    }
}
