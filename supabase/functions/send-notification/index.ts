import { serve } from "https://deno.land/std@0.168.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });

  try {
    const supabase = createClient(
      Deno.env.get("SUPABASE_URL")!,
      Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    );

    const { recipient_id, title, body, data } = await req.json();

    if (!recipient_id || typeof recipient_id !== "string" || !recipient_id.match(/^[a-zA-Z0-9_\-\.]+$/)) {
      return new Response(JSON.stringify({ error: "Invalid recipient_id" }), {
        status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // Get FCM token
    const { data: user, error } = await supabase
      .from("users")
      .select("fcm_token, display_name")
      .eq("uid", recipient_id)
      .single();

    if (error || !user?.fcm_token) {
      return new Response(JSON.stringify({ error: "User or FCM token not found" }), {
        status: 404, headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const fcmUrl = "https://fcm.googleapis.com/fcm/send";
    const serverKey = Deno.env.get("FCM_SERVER_KEY");

    if (!serverKey) {
      // Save to notifications table as fallback
      await supabase.from("notifications").insert({
        user_id: recipient_id,
        title: title ?? "New message",
        body: body ?? "",
        type: data?.type ?? "MESSAGE",
        data: data ?? {},
      });
      return new Response(JSON.stringify({ ok: true, method: "db_fallback" }), {
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const fcmRes = await fetch(fcmUrl, {
      method: "POST",
      headers: {
        "Authorization": `key=${serverKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        to: user.fcm_token,
        notification: { title: title ?? "New message", body: body ?? "" },
        data: data ?? {},
        priority: "high",
        android: { priority: "high" },
      }),
    });

    const fcmData = await fcmRes.json();

    // Also store in notifications table
    await supabase.from("notifications").insert({
      user_id: recipient_id,
      title: title ?? "New message",
      body: body ?? "",
      type: data?.type ?? "MESSAGE",
      data: data ?? {},
    });

    return new Response(JSON.stringify({ ok: true, fcm: fcmData }), {
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: err.message }), {
      status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
