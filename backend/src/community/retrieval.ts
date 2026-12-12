import type { AuthenticatedContext } from "../auth/middleware";
import type { AuthStore } from "../auth/store";
import { AppError } from "../core/errors";
import { CommunityStore } from "./store";

export interface AuthorizedCommunitySource {
  sourceId: string;
  type: string;
  threadId: string;
  snippet: string;
  timestampEpochMs: number;
  createdAtEpochMs: number;
  placeIds: string[];
  revision: number;
  canonicalLink: string;
  provenance: string;
  visibility: string;
  untrusted: boolean;
}

export interface CommunitySourcePage {
  items: AuthorizedCommunitySource[];
  nextCursor: string | null;
}

/** Context must come from auth middleware for THIS request, never JSON or a cached conversation. */
export interface CommunityRetrieval {
  query(viewer: AuthenticatedContext, request: unknown): Promise<CommunitySourcePage>;
  queryAll?(viewer: AuthenticatedContext, request: unknown): Promise<CommunitySourcePage>;
  comments(viewer: AuthenticatedContext, threadId: string, request: unknown): Promise<CommunitySourcePage>;
}

export function createCommunityRetrieval(store: CommunityStore, authStore: AuthStore): CommunityRetrieval {
  async function current(viewer: AuthenticatedContext) {
    if (!viewer || (await authStore.isJtiRevoked(viewer.jti)) || (await authStore.isSessionFamilyRevoked(viewer.sessionId))) {
      throw new AppError(401, "UNAUTHORIZED", "Sesi tidak tersedia");
    }
    const user = await authStore.findActiveUserById(viewer.userId);
    if (!user) throw new AppError(401, "UNAUTHORIZED", "Akun tidak tersedia");
    return { userId: user.userId, role: user.role };
  }

  async function activeAuthors(viewer: AuthenticatedContext, page: CommunitySourcePage) {
    const actor = await current(viewer), items: AuthorizedCommunitySource[] = [];
    // At most 20 sources and 40 active-author lookups. No unrestricted corpus export.
    for (const source of page.items) {
      const record = store.get(actor, source.sourceId), root = store.get(actor, record.threadId);
      if ((await authStore.findActiveUserById(record.authorUserId)) && (await authStore.findActiveUserById(root.authorUserId))) {
        items.push(source);
      }
    }
    return { items, nextCursor: page.nextCursor };
  }

  return {
    async query(viewer, request) { return activeAuthors(viewer, store.retrieve(await current(viewer), request)); },
    async queryAll(viewer, request) { return activeAuthors(viewer, store.retrieveMatchingContent(await current(viewer), request)); },
    async comments(viewer, thread, request) { return activeAuthors(viewer, store.retrieveComments(await current(viewer), thread, request)); },
  };
}
