package dev.tsdroid.bridge

import dev.tslib.Channel
import dev.tslib.ServerInfo
import dev.tslib.User

// JNI creates new objects on every poll. Avoid invalidating a whole screen for identical data.
internal inline fun <T> List<T>.sameSnapshot(next: List<T>, same: (T, T) -> Boolean): Boolean =
    size == next.size && indices.all { same(this[it], next[it]) }

internal fun User.sameMember(b: User) =
    id == b.id && uid == b.uid && databaseId == b.databaseId && channelId == b.channelId &&
        nickname == b.nickname && clientType == b.clientType && isTalking == b.isTalking &&
        isInputMuted == b.isInputMuted && isOutputMuted == b.isOutputMuted &&
        hasInputHardware == b.hasInputHardware && hasOutputHardware == b.hasOutputHardware &&
        isAway == b.isAway && isRecording == b.isRecording && isPrioritySpeaker == b.isPrioritySpeaker &&
        isChannelCommander == b.isChannelCommander && isTalker == b.isTalker && talkPower == b.talkPower &&
        awayMessage == b.awayMessage && serverGroups.contentEquals(b.serverGroups) &&
        channelGroup == b.channelGroup && platform == b.platform && version == b.version &&
        country == b.country && description == b.description && avatarId == b.avatarId && iconId == b.iconId

internal fun Channel.sameChannel(b: Channel) =
    id == b.id && parentId == b.parentId && name == b.name && topic == b.topic &&
        description == b.description && order == b.order && isPermanent == b.isPermanent &&
        isSemiPermanent == b.isSemiPermanent && isDefault == b.isDefault && hasPassword == b.hasPassword &&
        codec == b.codec && codecQuality == b.codecQuality && maxClients == b.maxClients &&
        maxFamilyClients == b.maxFamilyClients && neededTalkPower == b.neededTalkPower &&
        iconId == b.iconId && permissionHints == b.permissionHints

internal fun ServerInfo.sameServer(b: ServerInfo) =
    name == b.name && platform == b.platform && version == b.version && maxClients == b.maxClients &&
        clientsOnline == b.clientsOnline && channelsOnline == b.channelsOnline && uptime == b.uptime &&
        welcomeMessage == b.welcomeMessage && iconId == b.iconId
