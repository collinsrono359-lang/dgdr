package com.chatworld.app.data.supabase

import android.util.Log
import com.chatworld.app.BuildConfig
import com.chatworld.app.data.models.*
import com.chatworld.app.utils.NetworkUtils
import com.chatworld.app.utils.NoConnectivityException
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.*
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SupabaseGroupSource"

// ── Serializable DTOs ────────────────────────────────────────────────────

@Serializable
data class SupabaseGroupMember(
    val id: String = "",
    @SerialName("group_id") val groupId: String = "",
    @SerialName("user_id") val userId: String = "",
    val role: String = "member",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("photo_url") val photoUrl: String = "",
    @SerialName("joined_at") val joinedAt: Long = System.currentTimeMillis(),
    @SerialName("invited_by") val invitedBy: String = "",
    @SerialName("is_muted") val isMuted: Boolean = false
) {
    fun toGroupMember() = GroupMember(
        id = id, groupId = groupId, userId = userId,
        role = runCatching { GroupRole.valueOf(role.uppercase()) }.getOrDefault(GroupRole.MEMBER),
        displayName = displayName, photoUrl = photoUrl,
        joinedAt = joinedAt, invitedBy = invitedBy, isMuted = isMuted
    )
}

@Serializable
data class SupabaseGroupInvite(
    val id: String = "",
    @SerialName("group_id") val groupId: String = "",
    @SerialName("invite_code") val inviteCode: String = "",
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("expires_at") val expiresAt: Long = 0L,
    @SerialName("max_uses") val maxUses: Int = 0,
    @SerialName("use_count") val useCount: Int = 0,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toGroupInvite() = GroupInvite(
        id = id, groupId = groupId, inviteCode = inviteCode,
        createdBy = createdBy, expiresAt = expiresAt, maxUses = maxUses,
        useCount = useCount, isActive = isActive, createdAt = createdAt
    )
}

@Serializable
data class SupabaseJoinRequest(
    val id: String = "",
    @SerialName("group_id") val groupId: String = "",
    @SerialName("user_id") val userId: String = "",
    val message: String = "",
    val status: String = "pending",
    @SerialName("reviewed_by") val reviewedBy: String = "",
    @SerialName("created_at") val createdAt: Long = System.currentTimeMillis(),
    @SerialName("reviewed_at") val reviewedAt: Long = 0L
) {
    fun toJoinRequest() = GroupJoinRequest(
        id = id, groupId = groupId, userId = userId, message = message,
        status = runCatching { JoinRequestStatus.valueOf(status.uppercase()) }
            .getOrDefault(JoinRequestStatus.PENDING),
        reviewedBy = reviewedBy, createdAt = createdAt, reviewedAt = reviewedAt
    )
}

// ── Group Source ──────────────────────────────────────────────────────────────

@Singleton
class SupabaseGroupSource @Inject constructor(
    private val client: SupabaseClient,
    private val networkUtils: NetworkUtils
) {
    private val conversations get() = client.postgrest["conversations"]
    private val groupMembers  get() = client.postgrest["group_members"]
    private val groupInvites  get() = client.postgrest["group_invites"]
    private val joinRequests  get() = client.postgrest["group_join_requests"]

    // ── Group CRUD ──────────────────────────────────────────────────────

    suspend fun createGroup(conv: Conversation): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            conversations.upsert(SupabaseConversation(
                id = conv.id,
                participantIds = conv.participantIds,
                isGroup = true,
                groupName = conv.groupName,
                groupDescription = conv.groupDescription,
                groupPhotoUrl = conv.groupPhotoUrl,
                adminIds = conv.adminIds,
                updatedAt = conv.updatedAt
            ))
            // Insert all members
            val members = conv.participantIds.map { uid ->
                SupabaseGroupMember(
                    id = UUID.randomUUID().toString(),
                    groupId = conv.id,
                    userId = uid,
                    role = if (uid in conv.adminIds) "owner" else "member"
                )
            }
            groupMembers.upsert(members)
        }.onFailure { Log.e(TAG, "createGroup failed: ${it.message}") }
    }

    suspend fun updateGroupInfo(
        groupId: String,
        name: String,
        description: String,
        photoUrl: String,
        bannerUrl: String,
        isPublic: Boolean,
        category: String,
        tags: List<String>,
        requireApproval: Boolean,
        isInviteOnly: Boolean,
        hideMemberList: Boolean,
        searchable: Boolean,
        antiSpam: Boolean,
        maxMembers: Int
    ): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            conversations.update({
                set("group_name", name)
                set("group_description", description)
                if (photoUrl.isNotBlank()) set("group_photo_url", photoUrl)
                if (bannerUrl.isNotBlank()) set("group_banner_url", bannerUrl)
                set("is_public_group", isPublic)
                set("group_category", category)
                set("group_tags", tags)
                set("require_approval", requireApproval)
                set("is_invite_only", isInviteOnly)
                set("hide_member_list", hideMemberList)
                set("searchable_group", searchable)
                set("anti_spam_enabled", antiSpam)
                set("group_max_members", maxMembers)
                set("updated_at", System.currentTimeMillis())
            }) { filter { eq("id", groupId) } }
        }.onFailure { Log.e(TAG, "updateGroupInfo failed: ${it.message}") }
    }

    // ── Members ─────────────────────────────────────────────────────────

    fun listenGroupMembers(groupId: String): Flow<List<GroupMember>> = callbackFlow {
        val ch = runCatching {
            client.realtime.createChannel("group_members_$groupId")
        }.getOrElse {
            Log.w(TAG, "Realtime unavailable: ${it.message}")
            awaitClose {}
            return@callbackFlow
        }
        runCatching {
            ch.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "group_members"
                filter = "group_id=eq.$groupId"
            }.collect { _ ->
                fetchMembers(groupId).onSuccess { trySend(it) }
            }
        }
        runCatching { ch.subscribe() }
        fetchMembers(groupId).onSuccess { trySend(it) }
        awaitClose { runCatching { client.realtime.removeChannel(ch) } }
    }

    private suspend fun fetchMembers(groupId: String): Result<List<GroupMember>> = runCatching {
        groupMembers.select { filter { eq("group_id", groupId) } }
            .decodeList<SupabaseGroupMember>().map { it.toGroupMember() }
    }.onFailure { Log.e(TAG, "fetchMembers failed: ${it.message}") }

    suspend fun addMember(groupId: String, userId: String, role: GroupRole, invitedBy: String): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            groupMembers.upsert(SupabaseGroupMember(
                id = UUID.randomUUID().toString(),
                groupId = groupId, userId = userId,
                role = role.name.lowercase(), invitedBy = invitedBy
            ))
            conversations.update({
                // We update participant_ids by calling rpc or doing a select+update
                // Done via a separate helper
            }) { filter { eq("id", "NOOP") } }
            addParticipant(groupId, userId)
        }.onFailure { Log.e(TAG, "addMember failed: ${it.message}") }
    }

    private suspend fun addParticipant(groupId: String, userId: String) {
        runCatching {
            val current = conversations.select { filter { eq("id", groupId) } }
                .decodeSingleOrNull<SupabaseConversation>() ?: return@runCatching
            if (userId in current.participantIds) return@runCatching
            val updated = current.participantIds + userId
            conversations.update({ set("participant_ids", updated) }) {
                filter { eq("id", groupId) }
            }
        }.onFailure { Log.w(TAG, "addParticipant failed: ${it.message}") }
    }

    suspend fun removeParticipant(groupId: String, userId: String) {
        runCatching {
            groupMembers.delete { filter { eq("group_id", groupId); eq("user_id", userId) } }
            val current = conversations.select { filter { eq("id", groupId) } }
                .decodeSingleOrNull<SupabaseConversation>() ?: return@runCatching
            val updated = current.participantIds - userId
            conversations.update({ set("participant_ids", updated) }) {
                filter { eq("id", groupId) }
            }
        }.onFailure { Log.w(TAG, "removeParticipant failed: ${it.message}") }
    }

    suspend fun updateMemberRole(groupId: String, userId: String, role: GroupRole): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            groupMembers.update({ set("role", role.name.lowercase()) }) {
                filter { eq("group_id", groupId); eq("user_id", userId) }
            }
            // Sync admin_ids / moderator_ids in conversations table
            val members = fetchMembers(groupId).getOrDefault(emptyList())
            val adminIds = members.filter { it.role == GroupRole.ADMIN || it.role == GroupRole.OWNER }
                .map { it.userId }
            val modIds = members.filter { it.role == GroupRole.MODERATOR }.map { it.userId }
            conversations.update({
                set("admin_ids", adminIds)
                set("moderator_ids", modIds)
            }) { filter { eq("id", groupId) } }
        }.onFailure { Log.e(TAG, "updateMemberRole failed: ${it.message}") }
    }

    // ── Invites ─────────────────────────────────────────────────────────

    suspend fun createInviteLink(
        groupId: String,
        createdBy: String,
        expiresAt: Long = 0L,
        maxUses: Int = 0
    ): Result<GroupInvite> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            val invite = SupabaseGroupInvite(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                inviteCode = generateCode(),
                createdBy = createdBy,
                expiresAt = expiresAt,
                maxUses = maxUses
            )
            groupInvites.upsert(invite)
            // Update group invite link
            val link = "${BuildConfig.SUPABASE_URL.replace("supabase.co", "app")}/invite/${invite.inviteCode}"
            conversations.update({
                set("group_invite_link", link)
                if (expiresAt > 0) set("group_invite_link_expiry", expiresAt)
            }) { filter { eq("id", groupId) } }
            invite.toGroupInvite()
        }.onFailure { Log.e(TAG, "createInviteLink failed: ${it.message}") }
    }

    suspend fun revokeInviteLink(inviteId: String): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            groupInvites.update({ set("is_active", false) }) { filter { eq("id", inviteId) } }
        }.onFailure { Log.e(TAG, "revokeInviteLink failed: ${it.message}") }
    }

    suspend fun getActiveInvites(groupId: String): Result<List<GroupInvite>> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            groupInvites.select { filter { eq("group_id", groupId); eq("is_active", true) } }
                .decodeList<SupabaseGroupInvite>().map { it.toGroupInvite() }
        }.onFailure { Log.e(TAG, "getActiveInvites failed: ${it.message}") }
    }

    // ── Join Requests ────────────────────────────────────────────────────

    fun listenJoinRequests(groupId: String): Flow<List<GroupJoinRequest>> = callbackFlow {
        val ch = runCatching {
            client.realtime.createChannel("join_requests_$groupId")
        }.getOrElse {
            awaitClose {}
            return@callbackFlow
        }
        runCatching {
            ch.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "group_join_requests"
                filter = "group_id=eq.$groupId"
            }.collect { _ ->
                fetchJoinRequests(groupId).onSuccess { trySend(it) }
            }
        }
        runCatching { ch.subscribe() }
        fetchJoinRequests(groupId).onSuccess { trySend(it) }
        awaitClose { runCatching { client.realtime.removeChannel(ch) } }
    }

    private suspend fun fetchJoinRequests(groupId: String): Result<List<GroupJoinRequest>> = runCatching {
        joinRequests.select { filter { eq("group_id", groupId); eq("status", "pending") } }
            .decodeList<SupabaseJoinRequest>().map { it.toJoinRequest() }
    }.onFailure { Log.e(TAG, "fetchJoinRequests failed: ${it.message}") }

    suspend fun approveJoinRequest(requestId: String, groupId: String, userId: String, reviewerId: String): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            joinRequests.update({
                set("status", "approved")
                set("reviewed_by", reviewerId)
                set("reviewed_at", System.currentTimeMillis())
            }) { filter { eq("id", requestId) } }
            addParticipant(groupId, userId)
            groupMembers.upsert(SupabaseGroupMember(
                id = UUID.randomUUID().toString(),
                groupId = groupId, userId = userId, role = "member", invitedBy = reviewerId
            ))
        }.onFailure { Log.e(TAG, "approveJoinRequest failed: ${it.message}") }
    }

    suspend fun rejectJoinRequest(requestId: String, reviewerId: String): Result<Unit> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            joinRequests.update({
                set("status", "rejected")
                set("reviewed_by", reviewerId)
                set("reviewed_at", System.currentTimeMillis())
            }) { filter { eq("id", requestId) } }
        }.onFailure { Log.e(TAG, "rejectJoinRequest failed: ${it.message}") }
    }

    // ── Search ────────────────────────────────────────────────────────────

    suspend fun searchPublicGroups(query: String): Result<List<Conversation>> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            conversations.select {
                filter {
                    eq("is_group", true)
                    eq("searchable_group", true)
                    ilike("group_name", "%$query%")
                }
                limit(20)
            }.decodeList<SupabaseConversation>().map { it.toConversation() }
        }.onFailure { Log.e(TAG, "searchPublicGroups failed: ${it.message}") }
    }

    // ── Media Upload ──────────────────────────────────────────────────────

    suspend fun uploadGroupPhoto(groupId: String, bytes: ByteArray, ext: String = "jpg"): Result<String> {
        if (!networkUtils.isOnline()) return Result.failure(NoConnectivityException())
        return runCatching {
            val path = "group_$groupId.$ext"
            client.storage["group-photos"].upload(path, bytes, upsert = true)
            "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/group-photos/$path"
        }.onFailure { Log.e(TAG, "uploadGroupPhoto failed: ${it.message}") }
    }

    private fun generateCode(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        return (1..12).map { chars.random() }.joinToString("")
    }
}
