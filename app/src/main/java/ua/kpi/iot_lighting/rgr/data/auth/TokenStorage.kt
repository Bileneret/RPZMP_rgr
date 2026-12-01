package ua.kpi.iot_lighting.rgr.data.auth

interface TokenStorage {
    fun read(): String?
    fun write(token: String?)
    fun clear()
}
