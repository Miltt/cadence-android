package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.HomeRepairService
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Stars
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.catalog.ServiceLogoHelper
import com.example.data.model.EntrySubtype
import com.example.data.model.SubscriptionCategory
import com.example.ui.theme.MonoChipTextStyle

@Composable
fun CadenceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val shape = MaterialTheme.shapes.medium
    val colors = CardDefaults.cardColors(containerColor = containerColor)

    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            content = content
        )
    }
}

@Composable
fun ServiceAvatarBadge(
    name: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    logoUrl: String = "",
    websiteUrl: String = ""
) {
    val accent = Color(colorHex)
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotEmpty() }
        .take(2)
        .map { it.first().uppercaseChar() }
        .joinToString("")
        .ifEmpty { "S" }

    val resolvedLogo = remember(logoUrl, websiteUrl) {
        ServiceLogoHelper.resolveLogoUrl(logoUrl, websiteUrl)
    }
    var imageLoaded by remember(resolvedLogo) { mutableStateOf(false) }
    var imageFailed by remember(resolvedLogo) { mutableStateOf(false) }

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                if (imageLoaded) Color.White.copy(alpha = 0.94f)
                else accent.copy(alpha = 0.16f)
            )
            .border(1.dp, accent.copy(alpha = 0.40f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (!imageLoaded || imageFailed || resolvedLogo.isEmpty()) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }

        if (resolvedLogo.isNotEmpty() && !imageFailed) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(resolvedLogo)
                    .crossfade(true)
                    .build(),
                contentDescription = "$name logo",
                contentScale = ContentScale.Fit,
                onSuccess = { imageLoaded = true },
                onError = { imageFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding((size * 0.16f).coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(8.dp))
            )
        }
    }
}

@Composable
fun CountdownPill(
    label: String,
    daysUntil: Long,
    isTrial: Boolean,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
    isIncome: Boolean = false
) {
    val (bgColor, textColor) = when {
        isPaused -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        isIncome && daysUntil < 0L -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        isIncome -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        daysUntil <= 1L -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
        isTrial || daysUntil <= 3L -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(textColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isPaused) "Paused" else label,
                style = MonoChipTextStyle,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

fun categoryIcon(category: SubscriptionCategory): ImageVector = when (category) {
    SubscriptionCategory.SOFTWARE_SAAS -> Icons.Outlined.Cloud
    SubscriptionCategory.MEDIA_CONTENT -> Icons.Outlined.PlayCircle
    SubscriptionCategory.EDUCATION -> Icons.Outlined.School
    SubscriptionCategory.HEALTH_WELLNESS -> Icons.Outlined.FitnessCenter
    SubscriptionCategory.FOOD_BEVERAGE -> Icons.Outlined.Restaurant
    SubscriptionCategory.HOME_PROPERTY -> Icons.Outlined.HomeRepairService
    SubscriptionCategory.MOBILITY_LEASING -> Icons.Outlined.DirectionsCar
    SubscriptionCategory.TELECOMS_UTILITIES -> Icons.Outlined.Router
    SubscriptionCategory.COMMERCE_PERKS -> Icons.Outlined.LocalShipping
    SubscriptionCategory.PROFESSIONAL_B2B -> Icons.Outlined.BusinessCenter
    SubscriptionCategory.CULTURE_VENUES -> Icons.Outlined.TheaterComedy
    SubscriptionCategory.OTHER -> Icons.Outlined.MoreHoriz
}

fun incomeSubtypeIcon(subtype: EntrySubtype): ImageVector = when (subtype) {
    EntrySubtype.SALARY -> Icons.Outlined.WorkOutline
    EntrySubtype.BONUS_COMMISSION -> Icons.Outlined.Stars
    EntrySubtype.FREELANCE -> Icons.Outlined.BusinessCenter
    EntrySubtype.CAPITAL_GAINS -> Icons.AutoMirrored.Outlined.TrendingUp
    EntrySubtype.DIVIDENDS -> Icons.Outlined.AccountBalance
    EntrySubtype.INTEREST -> Icons.Outlined.Savings
    EntrySubtype.RENTAL -> Icons.Outlined.Home
    EntrySubtype.ROYALTIES -> Icons.Outlined.WorkspacePremium
    EntrySubtype.PASSIVE_OTHER -> Icons.Outlined.Payments
    EntrySubtype.BENEFITS_TRANSFER -> Icons.Outlined.HealthAndSafety
    EntrySubtype.OTHER_INCOME -> Icons.Outlined.MoreHoriz
    else -> Icons.Outlined.Payments
}
