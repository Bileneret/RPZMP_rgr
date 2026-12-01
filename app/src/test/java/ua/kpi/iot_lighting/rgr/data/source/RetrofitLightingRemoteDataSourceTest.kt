package ua.kpi.iot_lighting.rgr.data.source

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ua.kpi.iot_lighting.rgr.data.remote.LightingApiService
import ua.kpi.iot_lighting.rgr.data.remote.dto.CreateLightRequestDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.FaultModeDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LightDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LoginRequestDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.LoginResponseDto
import ua.kpi.iot_lighting.rgr.data.remote.dto.PowerUpdateRequestDto

class RetrofitLightingRemoteDataSourceTest {

    private class FakeApi : LightingApiService {
        val lights = listOf(
            LightDto(1L, "Lamp", "Вулиця", 120, true, 47.91, 33.39, 100L),
        )
        var lastCreateRequest: CreateLightRequestDto? = null
        var lastPowerId: Long? = null
        var lastPowerRequest: PowerUpdateRequestDto? = null
        var lastDeletedId: Long? = null
        var faultMode: String = "none"
        var lastFaultRequest: FaultModeDto? = null

        override suspend fun login(request: LoginRequestDto): LoginResponseDto =
            error("login is not used")

        override suspend fun getLights(): List<LightDto> = lights

        override suspend fun createLight(request: CreateLightRequestDto): LightDto {
            lastCreateRequest = request
            return LightDto(
                id = 7L,
                name = request.name,
                zone = request.zone,
                powerW = request.powerW,
                isPoweredOn = true,
                latitude = request.latitude,
                longitude = request.longitude,
                lastUpdatedAt = 500L,
            )
        }

        override suspend fun setPower(id: Long, request: PowerUpdateRequestDto): LightDto {
            lastPowerId = id
            lastPowerRequest = request
            return lights.single().copy(id = id, isPoweredOn = request.isPoweredOn)
        }

        override suspend fun deleteLight(id: Long) {
            lastDeletedId = id
        }

        override suspend fun getFaultMode(): FaultModeDto = FaultModeDto(mode = faultMode)

        override suspend fun setFaultMode(request: FaultModeDto): FaultModeDto {
            lastFaultRequest = request
            faultMode = request.mode
            return request
        }
    }

    @Test
    fun `getLights delegates to api`() = runTest {
        val api = FakeApi()
        val source = RetrofitLightingRemoteDataSource(api)

        assertEquals(api.lights, source.getLights())
    }

    @Test
    fun `createLight wraps arguments into request dto`() = runTest {
        val api = FakeApi()
        val source = RetrofitLightingRemoteDataSource(api)

        val created = source.createLight(
            name = "Нова опора",
            zone = "Парк",
            powerW = 90,
            latitude = 47.9001,
            longitude = 33.4002,
        )

        assertEquals(
            CreateLightRequestDto(
                name = "Нова опора",
                zone = "Парк",
                powerW = 90,
                latitude = 47.9001,
                longitude = 33.4002,
            ),
            api.lastCreateRequest,
        )
        assertEquals(7L, created.id)
        assertEquals("Нова опора", created.name)
        assertEquals("Парк", created.zone)
        assertEquals(90, created.powerW)
    }

    @Test
    fun `setPower builds power update request and returns api response`() = runTest {
        val api = FakeApi()
        val source = RetrofitLightingRemoteDataSource(api)

        val updated = source.setPower(id = 42L, poweredOn = false)

        assertEquals(42L, api.lastPowerId)
        assertEquals(PowerUpdateRequestDto(isPoweredOn = false), api.lastPowerRequest)
        assertEquals(42L, updated.id)
        assertEquals(false, updated.isPoweredOn)
    }

    @Test
    fun `deleteLight forwards identifier`() = runTest {
        val api = FakeApi()
        RetrofitLightingRemoteDataSource(api).deleteLight(15L)

        assertEquals(15L, api.lastDeletedId)
    }

    @Test
    fun `fault mode is read and written as plain string`() = runTest {
        val api = FakeApi().apply { faultMode = "500" }
        val source = RetrofitLightingRemoteDataSource(api)

        assertEquals("500", source.getFaultMode())

        source.setFaultMode("slow")
        assertEquals(FaultModeDto(mode = "slow"), api.lastFaultRequest)
        assertEquals("slow", api.faultMode)
        assertNull(api.lastDeletedId)
    }
}
