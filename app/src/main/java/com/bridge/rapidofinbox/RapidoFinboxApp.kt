package com.bridge.rapidofinbox

import android.app.Application
import android.util.Log
import com.rapido.ewa.data.repository.EwaPreferencesRepository
import com.rapido.ewa.delegate.EwaDelegate
import com.rapido.ewa.network.HttpMethod
import com.rapido.ewa.network.PlatformPayload
import com.rapido.ewa.utils.NetworkResultHandler
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class RapidoFinboxApp : Application() {

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@RapidoFinboxApp)
            modules(
                module {
                    single { EwaTrackEventLogStore() }
                    single { EwaPreferencesRepository(androidContext()) }

                    single<EwaDelegate> {
                        val logStore: EwaTrackEventLogStore = get()
                        object : EwaDelegate {
                            override fun trackEvent(
                                eventName: String,
                                eventProperties: Map<String, Any>,
                            ) {
                                Log.d("RapidoFinbox", "ewa_event=$eventName props=$eventProperties")
                                logStore.record(eventName, eventProperties)
                            }

                            override suspend fun makeApiRequest(
                                method: HttpMethod,
                                relativeURL: String,
                                queryParams: HashMap<String, String>,
                                headerList: Map<String, String>,
                                requestBody: PlatformPayload?,
                                retryCount: Int,
                            ): NetworkResultHandler = NetworkResultHandler.Success(ByteArray(0))
                        }
                    }
                }
            )
        }
    }
}
