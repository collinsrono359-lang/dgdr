package com.chatworld.app.data.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

enum class GroupRole { OWNER, ADMIN, MODERATOR, MEMBER }

@Parcelize
data class GroupMember(
    val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val role: GroupRole = GroupRole.MEMBER,
    val displayName: String = "",
    val photoUrl: String = "",
    val joinedAt: Long = System.currentTimeMillis(),
    val invitedBy: String = "",
    val isMuted: Boolean = false
) : Parcelable

@Parcelize
data class GroupInvite(
    val id: String = "",
    val groupId: String = "",
    val inviteCode: String = "",
    val createdBy: String = "",
    val expiresAt: Long = 0L,
    val maxUses: Int = 0,
    val useCount: Int = 0,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) : Parcelable {
    fun isExpired(): Boolean = expiresAt > 0 && expiresAt < System.currentTimeMillis()
    fun isFull(): Boolean = maxUses > 0 && useCount >= maxUses
    fun isValid(): Boolean = isActive && !isExpired() && !isFull()
}

@Parcelize
data class GroupJoinRequest(
    val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val message: String = "",
    val status: JoinRequestStatus = JoinRequestStatus.PENDING,
    val reviewedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long = 0L,
    val displayName: String = "",
    val photoUrl: String = ""
) : Parcelable

enum class JoinRequestStatus { PENDING, APPROVED, REJECTED }

@Parcelize
data class GroupInfo(
    val groupId: String = "",
    val groupName: String = "",
    val groupPhotoUrl: String = "",
    val groupDescription: String = "",
    val groupBannerUrl: String = "",
    val isPublic: Boolean = false,
    val groupCategory: String = "",
    val groupTags: List<String> = emptyList(),
    val requireApproval: Boolean = false,
    val isInviteOnly: Boolean = false,
    val hideMemberList: Boolean = false,
    val searchableGroup: Boolean = true,
    val antiSpamEnabled: Boolean = true,
    val groupMaxMembers: Int = 256,
    val memberCount: Int = 0,
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val moderatorIds: List<String> = emptyList()
) : Parcelable
