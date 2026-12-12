package com.example.julang.rework.community;

/**
 * Extended Community API transport supporting binary media upload/download and public user profiles.
 */
public interface CommunityMediaApi extends CommunityApi {
    Response uploadMedia(String account, String session, String mime, byte[] payload);

    byte[] downloadRelativeImage(String relativePath);

    Response fetchPublicUser(String userId);
}
