package com.console.framework.privileged

import com.console.framework.api.ConsoleException
import com.console.framework.api.PackageFilter
import com.console.framework.api.PrivilegeBackendId
import com.console.framework.api.PrivilegeRouter
import com.console.framework.api.PrivilegedBackend
import com.console.framework.api.PrivilegedOperation
import kotlinx.coroutines.withTimeout

/** 特权路由（01 §3.1 / §4）：所有写操作经此后端分发，后端不可用抛 Denied，不降级 root。 */
class PrivilegeRouterImpl(backends: List<PrivilegedBackend>) : PrivilegeRouter {

    override val backends: Map<PrivilegeBackendId, PrivilegedBackend> =
        backends.associateBy { it.id }

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T> execute(backend: PrivilegeBackendId, op: PrivilegedOperation): T {
        val b = backends[backend]
            ?: throw ConsoleException.Denied("backend not registered: ${backend.wire}")
        if (!b.isAvailable()) throw ConsoleException.Denied("NotAvailable: ${backend.wire}")
        val p = op.params
        val result: Any = when (op.op) {
            "listPackages" -> b.listPackages(
                PackageFilter(
                    includeSystem = p["includeSystem"] == "true",
                    query = p["query"],
                    limit = p["limit"]?.toIntOrNull() ?: 200,
                )
            )
            "forceStop" -> b.forceStop(p.req("packageName"))
            "uninstall" -> b.uninstall(p.req("packageName"), keepData = p["keepData"] == "true")
            "enablePackage" -> b.enablePackage(p.req("packageName"))
            "disablePackage" -> b.disablePackage(p.req("packageName"), p["userHidden"] == "true")
            "grantPermission" -> b.grantPermission(p.req("packageName"), p.req("permission"))
            "revokePermission" -> b.revokePermission(p.req("packageName"), p.req("permission"))
            "setAppOp" -> b.setAppOp(p.req("packageName"), p.req("op"), p["mode"]?.toIntOrNull() ?: 0)
            "setApplicationHidden" -> b.setApplicationHidden(p.req("packageName"), p["hidden"] == "true")
            "setUninstallBlocked" -> b.setUninstallBlocked(p.req("packageName"), p["blocked"] == "true")
            "setPackagesSuspended" -> b.setPackagesSuspended(
                p["packages"]?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
                p["suspended"] == "true",
            )
            "setPermissionPolicy" -> b.setPermissionPolicy(p["policy"]?.toIntOrNull() ?: 0)
            "isDeviceOwnerActive" -> b.isDeviceOwnerActive()
            else -> throw ConsoleException.InvalidArgument("unknown privileged op: ${op.op}")
        }
        return result as T
    }

    override suspend fun availableMatrix(): Map<PrivilegeBackendId, Boolean> =
        backends.mapValues { (_, b) ->
            try {
                withTimeout(5000) { b.isAvailable() }
            } catch (_: Throwable) {
                false
            }
        }

    private fun Map<String, String>.req(key: String): String =
        this[key] ?: throw ConsoleException.InvalidArgument("missing param: $key")
}
