/*
 * Copyright (C) 2026 ZeroOne-OS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.quickstep.util

import android.app.KeyguardManager
import android.os.Process
import android.util.Log

/**
 * Decides whether Recents must hide the tasks of a user behind the lock placeholder.
 *
 * KeyguardManager#isDeviceLocked(userId) comes from TrustManagerService, which can keep a stale
 * "locked" for the user Launcher runs as after a fingerprint unlock with the screen off: the
 * device wakes straight to the home screen and the trust state is computed before WindowManager
 * drops the keyguard. Every task then shows a lock although the user is in front of the unlocked
 * home screen. The user Launcher runs as can only be locked while the keyguard is up, so a
 * "locked" with no keyguard is stale and ignored for that user. Other users (work profile,
 * private space) can be locked with no keyguard showing and keep the plain answer.
 *
 * If the lock state cannot be read at all, the tasks stay hidden: showing a locked user's
 * content by mistake is worse than an extra placeholder.
 */
object RecentsUserLockState {
    private const val TAG = "RecentsUserLockState"

    @JvmStatic
    fun isUserLocked(keyguardManager: KeyguardManager?, userId: Int): Boolean {
        if (keyguardManager == null) {
            Log.w(TAG, "isUserLocked($userId): no KeyguardManager, reporting not locked")
            return false
        }

        val deviceLocked =
            try {
                keyguardManager.isDeviceLocked(userId)
            } catch (e: RuntimeException) {
                Log.w(TAG, "isUserLocked($userId): isDeviceLocked failed, hiding tasks", e)
                return true
            }
        if (!deviceLocked) {
            return false
        }
        if (userId != Process.myUserHandle().identifier) {
            // A profile or another user: locked without any keyguard on screen is normal.
            return true
        }

        val keyguardLocked =
            try {
                keyguardManager.isKeyguardLocked
            } catch (e: RuntimeException) {
                Log.w(TAG, "isUserLocked($userId): isKeyguardLocked failed, hiding tasks", e)
                return true
            }
        return if (keyguardLocked) {
            true
        } else {
            Log.w(TAG, "isUserLocked($userId): device reported locked with no keyguard, ignoring")
            false
        }
    }
}
