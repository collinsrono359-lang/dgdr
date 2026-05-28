package com.chatworld.app.data.repository

import com.chatworld.app.data.models.*
import com.chatworld.app.data.supabase.SupabaseGroupSource
import com.chatworld.app.utils.SupabaseErrorDefender
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupRepository @Inject constructor(
    private val remote: SupabaseGroupSource
) {
    suspend fun createGroup(conv: Conversation): SupabaseErrorDefender.SafeResult<Unit> =
        SupabaseErrorDefender.defend(remote.createGroup(conv))

    suspend fun updateGroupInfo(
        groupId: String, name: String, description: String,
        photoUrl: String, bannerUrl: String, isPublic: Boolean,
        category: String, tags: List<String>, requireApproval: Boolean,
        isInviteOnly: Boolean, hideMemberList: Boolean, searchable: Boolean,
        antiSpam: Boolean, maxMembers: Int
    ): SupabaseErrorDefender.SafeResult<Unit> =
        SupabaseErrorDefender.defend(
            remote.updateGroupInfo(groupId, name, description, photoUrl, bannerUrl,
                isPublic, category, tags, requireApproval, isInviteOnly,
                hideMemberList, searchable, antiSpam, maxMembers)
        )

    fun listenGroupMembers(groupId: String): Flow<List<GroupMember>> =
        remote.listenGroupMembers(groupId)

    suspend fun addMember(groupId: String, userId: String, role: GroupRole, invitedBy: String) =
        SupabaseErrorDefender.defend(remote.addMember(groupId, userId, role, invitedBy))

    suspend fun removeMember(groupId: String, userId: String) =
        SupabaseErrorDefender.guard { remote.removeParticipant(groupId, userId) }

    suspend fun updateMemberRole(groupId: String, userId: String, role: GroupRole) =
        SupabaseErrorDefender.defend(remote.updateMemberRole(groupId, userId, role))

    suspend fun createInviteLink(
        groupId: String, createdBy: String,
        expiresAt: Long = 0L, maxUses: Int = 0
    ) = SupabaseErrorDefender.defend(
        remote.createInviteLink(groupId, createdBy, expiresAt, maxUses)
    )

    suspend fun revokeInviteLink(inviteId: String) =
        SupabaseErrorDefender.defend(remote.revokeInviteLink(inviteId))

    suspend fun getActiveInvites(groupId: String) =
        SupabaseErrorDefender.defend(remote.getActiveInvites(groupId))

    fun listenJoinRequests(groupId: String): Flow<List<GroupJoinRequest>> =
        remote.listenJoinRequests(groupId)

    suspend fun approveJoinRequest(requestId: String, groupId: String, userId: String, reviewerId: String) =
        SupabaseErrorDefender.defend(
            remote.approveJoinRequest(requestId, groupId, userId, reviewerId)
        )

    suspend fun rejectJoinRequest(requestId: String, reviewerId: String) =
        SupabaseErrorDefender.defend(remote.rejectJoinRequest(requestId, reviewerId))

    suspend fun searchPublicGroups(query: String) =
        SupabaseErrorDefender.defend(remote.searchPublicGroups(query))

    suspend fun uploadGroupPhoto(groupId: String, bytes: ByteArray, ext: String = "jpg") =
        SupabaseErrorDefender.defend(remote.uploadGroupPhoto(groupId, bytes, ext))
}
