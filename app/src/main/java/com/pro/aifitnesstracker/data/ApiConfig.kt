package com.pro.aifitnesstracker.data

import com.pro.aifitnesstracker.BuildConfig

object ApiConfig {
    val BASE_URL: String = BuildConfig.FITNESS_API_BASE_URL.trimEnd('/')
    /** Client API key from local.properties (or the FITNESS_API_KEY environment variable). */
    val API_KEY: String = BuildConfig.FITNESS_API_KEY
}
