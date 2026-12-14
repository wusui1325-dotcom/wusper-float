package com.wusper.floatpet

import android.app.Application
import com.wusper.floatpet.data.FloatRepository
import com.wusper.floatpet.engine.LogicEngine

class WusperFloatApp : Application() {

    lateinit var repository: FloatRepository
        private set

    lateinit var logicEngine: LogicEngine
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repository = FloatRepository(this)
        logicEngine = LogicEngine(this, repository)
    }

    companion object {
        @Volatile
        lateinit var instance: WusperFloatApp
            private set
    }
}
