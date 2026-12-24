package com.dsh.giteelite.feature.notifications

import com.dsh.giteelite.core.model.NotificationThread

data class NotificationRepoGroup(
    val repo: String,
    val threads: List<NotificationThread>,
) {
    val unreadCount: Int get() = threads.count { it.unread }
}

/** 按仓库分组通知，保留仓库首次出现的顺序；无仓库归入“其他”。 */
fun groupNotificationsByRepo(items: List<NotificationThread>): List<NotificationRepoGroup> {
    val order = LinkedHashMap<String, MutableList<NotificationThread>>()
    items.forEach { t ->
        val key = t.repoFullName.ifBlank { "其他" }
        order.getOrPut(key) { mutableListOf() }.add(t)
    }
    return order.map { (repo, list) -> NotificationRepoGroup(repo, list) }
}
