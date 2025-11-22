/*
 * Copyright 2019 IceRock MAG Inc. Use of this source code is governed by the Apache 2.0 license.
 */

package dev.icerock.moko.geo

import dev.icerock.moko.permissions.Permission
import dev.icerock.moko.permissions.PermissionState
import dev.icerock.moko.permissions.PermissionsController
import dev.icerock.moko.permissions.location.COARSE_LOCATION
import dev.icerock.moko.permissions.location.LOCATION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import platform.CoreLocation.CLLocationAccuracy
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.kCLLocationAccuracyBest

actual class LocationTracker(
    actual val permissionsController: PermissionsController,
    accuracy: CLLocationAccuracy = kCLLocationAccuracyBest
) {
    private val locationsChannel = Channel<LatLng>(Channel.BUFFERED)
    private val extendedLocationsChannel = Channel<ExtendedLocation>(Channel.BUFFERED)
    private val trackerScope = CoroutineScope(Dispatchers.Main)
    private val tracker = Tracker(
        locationsChannel = locationsChannel,
        extendedLocationsChannel = extendedLocationsChannel,
        scope = trackerScope
    )
    private val locationManager = CLLocationManager().apply {
        delegate = tracker
        desiredAccuracy = accuracy
    }

    actual suspend fun startTracking(): Boolean {
        runCatching {
            permissionsController.providePermission(Permission.LOCATION)
        }

        // If at least COARSE_LOCATION is granted, strat location updates
        if (permissionsController.getPermissionState(Permission.COARSE_LOCATION) == PermissionState.Granted) {
            locationManager.startUpdatingLocation()

            return true
        }

        return false
    }

    actual fun stopTracking() {
        locationManager.stopUpdatingLocation()
    }

    actual fun getLocationsFlow(): Flow<LatLng> {
        return channelFlow {
            val sendChannel = channel
            val job = launch {
                while (isActive) {
                    val latLng = locationsChannel.receive()
                    sendChannel.send(latLng)
                }
            }

            awaitClose { job.cancel() }
        }
    }

    actual fun getExtendedLocationsFlow(): Flow<ExtendedLocation> {
        return channelFlow {
            val sendChannel = channel
            val job = launch {
                while (isActive) {
                    val extendedLocation = extendedLocationsChannel.receive()
                    sendChannel.send(extendedLocation)
                }
            }

            awaitClose { job.cancel() }
        }
    }
}
