package com.example.promo70.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Observador reactivo del estado real de conectividad de red del dispositivo Android.
 */
interface NetworkConnectivityObserver {
    val isConnectedFlow: Flow<Boolean>
    fun isCurrentlyConnected(): Boolean
}

/**
 * Implementación sobre [ConnectivityManager] para monitorear pérdida y recuperación real
 * de conectividad (RN-17, RNF-04).
 */
class AndroidNetworkConnectivityObserver(
    context: Context
) : NetworkConnectivityObserver {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override fun isCurrentlyConnected(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override val isConnectedFlow: Flow<Boolean> = callbackFlow {
        val availableNetworks = mutableSetOf<Network>()

        val emitCurrent = {
            trySend(availableNetworks.isNotEmpty() || isCurrentlyConnected())
        }

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                availableNetworks.add(network)
                trySend(true)
            }

            override fun onLost(network: Network) {
                availableNetworks.remove(network)
                trySend(availableNetworks.isNotEmpty() || isCurrentlyConnected())
            }

            override fun onUnavailable() {
                trySend(isCurrentlyConnected())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val hasInternet =
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (hasInternet) {
                    availableNetworks.add(network)
                } else {
                    availableNetworks.remove(network)
                }
                emitCurrent()
            }
        }

        trySend(isCurrentlyConnected())

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
        }

        awaitClose {
            runCatching {
                connectivityManager.unregisterNetworkCallback(callback)
            }
        }
    }.distinctUntilChanged()
}
