package com.newtube.mobile.ui.common;

import android.util.Base64;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared Shorts identification helpers for the phone UI. FLOW renders real Shorts in the Home
 * shelf, the dedicated Shorts grid/player and populated channel Shorts tabs. Callers can still
 * exclude Shorts from ordinary recommendation feeds where mixing vertical clips with regular
 * videos would be the wrong presentation.
 *
 * <p>A Short is what the item itself says it is ({@link Video#isShorts}: a reel renderer, the Shorts
 * badge or tile style, or a lockup whose tap opens the reel player - see MediaServiceCore's
 * ItemWrapper.isShorts), never a guess from its duration - a guess would also misclassify ordinary videos.
 */
public final class ShortsFilter {
    private ShortsFilter() {
    }

    public static boolean isShort(Video video) {
        return video != null && (video.isShorts || isShortsTile(video));
    }

    /**
     * A non-video card that links into a Shorts list - for example the channel's Shorts tab
     * represented by browse params, or a nested tab/guide tile. Recognizing the tile prevents it
     * from being mistaken for a playable video card; populated channel Shorts tabs are rendered
     * separately by the channel screen.
     *
     * <p>The title is only a fallback: a real channel or playlist may itself be called "Shorts".
     * A channel card without tab params and a playlist card (it has its playlist id) are kept.
     */
    static boolean isShortsTile(Video video) {
        if (video.videoId != null || video.playlistId != null) {
            return false;
        }
        if (isShortsTabParams(video.playlistParams)) {
            return true;
        }
        boolean tabLink = video.hasNestedItems() || (video.channelId != null && video.playlistParams != null);
        return tabLink && isShortsName(video.getTitle());
    }

    /**
     * Whether channel browse params open the channel's Shorts tab. They are a base64 protobuf
     * (URL-encoded on the way in). YouTube's TV client names the tab inside field 110 / field 2:
     * Shorts {@code 8gYHEgVyAIABAg==} sets field 14, where Videos sets 13 ({@code 8gYHEgVqAIABAg==}),
     * Live 9 and Playlists 12. The web client sends Shorts as field 2 = "shorts" plus 110 / 1 / 19
     * ({@code EgZzaG9ydHPyBgUKA5oBAA==}). Anything unreadable is not Shorts.
     */
    static boolean isShortsTabParams(String params) {
        byte[] proto = decodeParams(params);
        if (proto == null) {
            return false;
        }
        byte[] tab = ProtoReader.field(proto, 110);
        if (tab != null) {
            byte[] tv = ProtoReader.field(tab, 2);
            if (tv != null && ProtoReader.has(tv, 14)) {
                return true;
            }
            byte[] web = ProtoReader.field(tab, 1);
            if (web != null && ProtoReader.has(web, 19)) {
                return true;
            }
        }
        byte[] name = ProtoReader.field(proto, 2);
        return name != null && "shorts".equals(new String(name, StandardCharsets.UTF_8));
    }

    private static byte[] decodeParams(String params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        try {
            String base64 = URLDecoder.decode(params, "UTF-8").replace('-', '+').replace('_', '/');
            return Base64.decode(base64, Base64.DEFAULT);
        } catch (Exception e) { // not base64 / not URL-encoded: not tab params
            return null;
        }
    }

    /** Just enough protobuf to find a field: its first occurrence. */
    static final class ProtoReader {
        private ProtoReader() {
        }

        /** Field {@code number}'s bytes when it is length-delimited, else null. */
        static byte[] field(byte[] data, int number) {
            return scan(data, number, true);
        }

        /** Whether field {@code number} is present, whatever its wire type. */
        static boolean has(byte[] data, int number) {
            return scan(data, number, false) != null;
        }

        private static byte[] scan(byte[] data, int number, boolean bytesOnly) {
            int[] pos = {0};
            try {
                while (pos[0] < data.length) {
                    long key = varint(data, pos);
                    int field = (int) (key >>> 3);
                    int wire = (int) (key & 7);
                    int start = pos[0];
                    switch (wire) {
                        case 0:
                            varint(data, pos);
                            break;
                        case 1:
                            pos[0] += 8;
                            break;
                        case 2:
                            long len = varint(data, pos);
                            if (len < 0 || len > data.length - pos[0]) { // no overflow on huge lengths
                                return null;
                            }
                            start = pos[0];
                            pos[0] += (int) len;
                            break;
                        case 5:
                            pos[0] += 4;
                            break;
                        default:
                            return null;
                    }
                    if (pos[0] > data.length) {
                        return null;
                    }
                    if (field == number && (wire == 2 || !bytesOnly)) {
                        return Arrays.copyOfRange(data, start, pos[0]);
                    }
                }
            } catch (RuntimeException e) { // truncated varint, or anything else malformed
                return null;
            }
            return null;
        }

        private static long varint(byte[] data, int[] pos) {
            long result = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                byte b = data[pos[0]++];
                result |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
            }
            throw new ArrayIndexOutOfBoundsException();
        }
    }

    private static boolean isShortsName(CharSequence title) {
        if (title == null) {
            return false;
        }
        String name = title.toString().trim();
        return "Shorts".equalsIgnoreCase(name) || "#Shorts".equalsIgnoreCase(name);
    }

    /** {@code videos} without its Shorts, in order (the same list when it has none). */
    public static List<Video> withoutShorts(List<Video> videos) {
        if (videos == null || !containsShort(videos)) {
            return videos;
        }
        List<Video> result = new ArrayList<>(videos.size());
        for (Video video : videos) {
            if (!isShort(video)) {
                result.add(video);
            }
        }
        return result;
    }

    /**
     * Whether a channel group is specifically the Shorts section. The channel screen keeps a
     * populated group as a real tab; this check lets it skip a named Shorts tab that the service
     * has already emptied (for example because the account's hide-content preference removed it).
     */
    public static boolean isShortsSection(String title, String localizedLabel, List<Video> videos) {
        if (title == null) {
            return false;
        }
        String name = title.trim();
        boolean named = "Shorts".equalsIgnoreCase(name)
                || (localizedLabel != null && localizedLabel.trim().equalsIgnoreCase(name));
        if (!named) {
            return false;
        }
        if (videos != null) {
            for (Video video : videos) {
                if (video != null && !isShort(video)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean containsShort(List<Video> videos) {
        for (Video video : videos) {
            if (isShort(video)) {
                return true;
            }
        }
        return false;
    }
}
