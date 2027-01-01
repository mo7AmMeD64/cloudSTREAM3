// Signed-in TMDB search and posting. The TMDB key never reaches the APK.
import { createClient } from "npm:@supabase/supabase-js@2";

const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
  auth: { persistSession: false },
});
const reply = (body: unknown, status = 200) => Response.json(body, { status });

async function tmdb(path: string, params: Record<string, string>) {
  const { data: key } = await db.rpc("community_tmdb_key");
  const query = new URLSearchParams({ ...params, language: "en-US", api_key: String(key) });
  const res = await fetch(`https://api.themoviedb.org/3${path}?${query}`);
  return res.ok ? await res.json() : null;
}

// Arabic works keep their Arabic name. Everything else gets the English one, which
// is readable and is what most sources are searched by.
const titleOf = (m: any) =>
  (m.original_language === "ar" ? m.original_title ?? m.original_name : null) ||
  (m.title ?? m.name ?? "");

const slim = (m: any, type: string) => ({
  tmdb_id: m.id,
  media_type: type,
  title: titleOf(m),
  year: (m.release_date ?? m.first_air_date ?? "").slice(0, 4) || null,
  poster_path: m.poster_path ?? null,
});

Deno.serve(async (req) => {
  try {
    const token = req.headers.get("Authorization")?.replace("Bearer ", "") ?? "";
    const { data: { user } } = await db.auth.getUser(token);
    if (!user) return reply({ message: "not_signed_in" }, 401);
    const body = await req.json();

    if (body.action === "search") {
      const q = String(body.query ?? "").trim().slice(0, 100);
      if (!q) return reply({ results: [] });
      const data = await tmdb("/search/multi", { query: q, include_adult: "false" });
      if (!data) return reply({ message: "tmdb_failed" }, 502);
      return reply({
        results: data.results
          .filter((m: any) => (m.media_type === "movie" || m.media_type === "tv") && !m.adult)
          .slice(0, 20)
          .map((m: any) => slim(m, m.media_type)),
      });
    }

    if (body.action === "post") {
      const type = body.media_type;
      const id = Number(body.tmdb_id);
      if ((type !== "movie" && type !== "tv") || !Number.isInteger(id) || id <= 0) {
        return reply({ message: "invalid" }, 400);
      }
      const media = await tmdb(`/${type}/${id}`, {});
      if (!media || media.adult) return reply({ message: "invalid" }, 400);
      const item = slim(media, type);
      const { error } = await db.rpc("community_create_post", {
        p_user: user.id,
        p_tmdb_id: id,
        p_media_type: type,
        p_title: item.title,
        p_year: item.year,
        p_poster_path: item.poster_path,
        p_note: String(body.note ?? ""),
      });
      return error ? reply({ message: error.message }, 400) : reply({ ok: true });
    }
    // Pictures are stored here only, so the weekly limit cannot be skipped.
    if (body.action === "avatar") {
      const data = String(body.image ?? "");
      if (!data || data.length > 280_000) return reply({ message: "invalid" }, 400);
      const bytes = Uint8Array.from(atob(data), (c) => c.charCodeAt(0));
      const jpeg = bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
      if (!jpeg || bytes.length > 204_800) return reply({ message: "invalid" }, 400);
      const { data: claim, error } = await db.rpc("community_claim_avatar", { p_user: user.id });
      if (error) return reply({ message: "server_error" }, 500);
      if (claim.status !== "ok") return reply({ status: claim.status });
      // One file per account: the new picture replaces the old one.
      const upload = await db.storage.from("avatars")
        .upload(`${user.id}.jpg`, bytes, { contentType: "image/jpeg", upsert: true });
      await db.rpc("community_finish_avatar", { p_user: user.id, p_claim: claim.claim, p_ok: !upload.error });
      return upload.error ? reply({ message: "server_error" }, 500) : reply({ status: "ok" });
    }

    if (body.action === "remove_avatar") {
      await db.rpc("community_clear_avatar", { p_user: user.id });
      await db.storage.from("avatars").remove([`${user.id}.jpg`]);
      return reply({ status: "ok" });
    }
    // Admin only, checked in the database: ban the author of a post or a comment
    // for good, then delete the account with everything it owns.
    if (body.action === "remove_user") {
      const post = Number(body.post_id) || null;
      const comment = Number(body.comment_id) || null;
      const { data, error } = await db.rpc("community_ban_and_remove", {
        p_admin: user.id,
        p_post: post,
        p_comment: comment,
      });
      if (error) return reply({ message: "server_error" }, 500);
      if (data.status !== "ok") return reply({ status: data.status });
      await db.storage.from("avatars").remove([`${data.user}.jpg`]);
      const gone = await db.auth.admin.deleteUser(data.user);
      return reply({ status: gone.error ? "delete_failed" : "ok" });
    }
    return reply({ message: "invalid" }, 400);
  } catch {
    return reply({ message: "server_error" }, 500);
  }
});
