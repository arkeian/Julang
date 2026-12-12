import fs from "node:fs";
import path from "node:path";
import type { AuthStore } from "../auth/store";
import type { CommunityStore, SeedBatchInput } from "./store";

interface SeedCorpusFile {
  schemaVersion: number;
  users: Array<{ id: string; username: string; displayName: string; badge?: string | null; bio?: string; interests?: string[] }>;
  threads: SeedBatchInput["threads"];
  comments: SeedBatchInput["comments"];
}

export function resolveSeedCorpusPath(explicitPath?: string): string | null {
  if (explicitPath && fs.existsSync(explicitPath)) return explicitPath;
  const candidates = [
    path.resolve(process.cwd(), "../app/src/main/assets/rework/community/community_seed_v1.json"),
    path.resolve(process.cwd(), "app/src/main/assets/rework/community/community_seed_v1.json"),
    path.resolve(__dirname, "../../../app/src/main/assets/rework/community/community_seed_v1.json"),
    path.resolve(__dirname, "../../../../app/src/main/assets/rework/community/community_seed_v1.json"),
  ];
  return candidates.find((c) => fs.existsSync(c)) ?? null;
}

export async function seedCommunityCorpusIfEmpty(
  authStore: AuthStore,
  communityStore: CommunityStore,
  explicitPath?: string
): Promise<{ seeded: boolean; users: number; threads: number; comments: number }> {
  const current = communityStore.counts();
  if (current.threads > 0) return { seeded: false, users: 0, threads: current.threads, comments: current.comments };

  const resolvedPath = resolveSeedCorpusPath(explicitPath);
  if (!resolvedPath) return { seeded: false, users: 0, threads: 0, comments: 0 };

  const parsed = JSON.parse(fs.readFileSync(resolvedPath, "utf8")) as SeedCorpusFile;
  const idMap = new Map<string, string>();
  for (const u of parsed.users) {
    const username = u.username.trim().toLowerCase();
    let existing = await authStore.findActiveUserByUsername(username);
    if (!existing) {
      existing = await authStore.createUser({
        username,
        email: `${username}@komunitas.julang.id`,
        displayName: u.displayName,
        role: "MEMBER",
        badge: u.badge ?? null,
        avatarUrl: null,
        bio: u.bio ?? "",
        interests: u.interests ?? [],
        language: "id",
        privacy: { profileVisibility: "PUBLIC", remoteAiConsent: false },
        authProvider: "PASSWORD",
        googleSub: null,
        passwordHash: "!locked_seed_account",
      });
    }
    idMap.set(u.id, existing.userId);
  }

  const mapUid = (uid: string) => idMap.get(uid) ?? uid;
  const finalCounts = communityStore.seedBatch({
    threads: parsed.threads.map((t) => ({ ...t, authorUserId: mapUid(t.authorUserId), votes: t.votes.map((v) => ({ userId: mapUid(v.userId), value: v.value })) })),
    comments: parsed.comments.map((c) => ({ ...c, authorUserId: mapUid(c.authorUserId), votes: c.votes.map((v) => ({ userId: mapUid(v.userId), value: v.value })) })),
  });
  return { seeded: true, users: idMap.size, threads: finalCounts.threads, comments: finalCounts.comments };
}
