package com.rustor.core.domain.repository

import com.rustor.core.model.AppId
import com.rustor.core.model.DevicePackageState
import com.rustor.core.model.PackageAction
import kotlinx.coroutines.flow.Flow

interface PackageOperationsRepository {
    fun observe(appId: AppId): Flow<DevicePackageState>

    fun start(appId: AppId, action: PackageAction)

    fun continuePending(appId: AppId)
}
