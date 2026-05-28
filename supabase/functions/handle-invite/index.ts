import { serve } from "https://deno.land/std@0.168.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabase = createClient(
      Deno.env.get("SUPABASE_URL")!,
      Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
      { global: { headers: { Authorization: authHeader } } }
    );

    const userSupabase = createClient(
      Deno.env.get("SUPABASE_URL")!,
      Deno.env.get("SUPABASE_ANON_KEY")!,
      { global: { headers: { Authorization: authHeader } } }
    );

    const { data: { user }, error: authError } = await userSupabase.auth.getUser();
    if (authError || !user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { invite_code, action } = await req.json(); // action: 'info' | 'join'

    if (!invite_code || typeof invite_code !== "string" || !invite_code.match(/^[a-zA-Z0-9_\-=+/]+$/)) {
      return new Response(JSON.stringify({ error: "Invalid invite code" }), {
        status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // Look up invite
    const { data: invite, error: inviteError } = await supabase
      .from("group_invites")
      .select("*, conversations(id, group_name, group_photo_url, group_description, participant_ids, require_approval, is_invite_only, group_max_members)")
      .eq("invite_code", invite_code)
      .eq("is_active", true)
      .single();

    if (inviteError || !invite) {
      return new Response(JSON.stringify({ error: "Invite not found or expired" }), {
        status: 404, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // Check expiry
    const now = Date.now();
    if (invite.expires_at > 0 && invite.expires_at < now) {
      await supabase.from("group_invites").update({ is_active: false }).eq("id", invite.id);
      return new Response(JSON.stringify({ error: "Invite link has expired" }), {
        status: 410, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // Check use count
    if (invite.max_uses > 0 && invite.use_count >= invite.max_uses) {
      return new Response(JSON.stringify({ error: "Invite link has reached maximum uses" }), {
        status: 410, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const group = invite.conversations;
    const uid = user.id;

    if (action === "info") {
      return new Response(JSON.stringify({
        group_id: group.id,
        group_name: group.group_name,
        group_photo_url: group.group_photo_url,
        group_description: group.group_description,
        member_count: group.participant_ids?.length ?? 0,
        require_approval: group.require_approval,
      }), { headers: { ...corsHeaders, "Content-Type": "application/json" } });
    }

    if (action === "join") {
      // Check if already a member
      const alreadyMember = group.participant_ids?.includes(uid);
      if (alreadyMember) {
        return new Response(JSON.stringify({ ok: true, already_member: true, group_id: group.id }), {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
        });
      }

      // Check max members
      if (group.participant_ids?.length >= group.group_max_members) {
        return new Response(JSON.stringify({ error: "Group is full" }), {
          status: 409, headers: { ...corsHeaders, "Content-Type": "application/json" },
        });
      }

      if (group.require_approval) {
        // Create join request
        await supabase.from("group_join_requests").upsert({
          group_id: group.id,
          user_id: uid,
          status: "pending",
        });
        return new Response(JSON.stringify({ ok: true, pending_approval: true, group_id: group.id }), {
          headers: { ...corsHeaders, "Content-Type": "application/json" },
        });
      }

      // Direct join
      await supabase.from("conversations").update({
        participant_ids: [...(group.participant_ids ?? []), uid],
      }).eq("id", group.id);

      await supabase.from("group_members").upsert({
        group_id: group.id,
        user_id: uid,
        role: "member",
        invited_by: invite.created_by,
      });

      // Increment use count
      await supabase.from("group_invites").update({ use_count: invite.use_count + 1 }).eq("id", invite.id);

      return new Response(JSON.stringify({ ok: true, joined: true, group_id: group.id }), {
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    return new Response(JSON.stringify({ error: "Unknown action" }), {
      status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: err.message }), {
      status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
