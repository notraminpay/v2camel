package com.v2camel.android.service

import android.app.Service
import android.net.Network

interface ServiceControl {
    fun getService(): Service
    fun stopService()
    fun setUnderlyingNetworks(networks: Array<Network>?): Boolean = false
    fun getHevTunnelStats(): LongArray? = null
}
