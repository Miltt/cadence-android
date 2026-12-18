package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object CalendarRoute

@Serializable
data object InsightsRoute

@Serializable
data object SettingsRoute

@Serializable
data class SubscriptionEditorRoute(val entryId: Long? = null)

@Serializable
data class SubscriptionDetailRoute(val entryId: Long)
