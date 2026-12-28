package com.tarik.dinle.core;

import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.channel.ChannelInfoItem;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.playlist.PlaylistInfo;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.AudioTrackType;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** YouTube ile ilgili her sey: arama, oneriler, oynatma listeleri, ses akisi. */
public final class Yt {
    private Yt() { }

    private static boolean inited;

    public static synchronized void init() {
        if (inited) return;
        NewPipe.init(HttpDownloader.get(), new Localization("tr", "TR"), new ContentCountry("NL"));
        inited = true;
    }

    private static StreamingService yt() {
        init();
        return ServiceList.YouTube;
    }

    /* ------------------------------------------------------------------ arama */

    /** YouTube'daki bir oynatma listesi (arama sonucunda). */
    public static final class PlaylistRef {
        public String url, title, uploader, thumb;
        public long count = -1;
    }

    /** Bir kanal / sanatci. */
    public static final class ArtistRef {
        public String url, name, avatar;
        public long subscribers = -1;
    }

    /** Arama sonucu satiri: sarki, oynatma listesi ya da sanatci. */
    public static final class Entry {
        public Track track;
        public PlaylistRef playlist;
        public ArtistRef artist;
    }

    /** Arama filtreleri: all, music_songs, videos, playlists, music_albums, channels. */
    public static final String[] FILTERS = {"all", "music_songs", "videos", "playlists", "music_albums", "channels"};

    public static final class SearchPage {
        public final List<Entry> entries;
        final SearchQueryHandler handler;
        final Page next;

        SearchPage(List<Entry> entries, SearchQueryHandler handler, Page next) {
            this.entries = entries;
            this.handler = handler;
            this.next = next;
        }

        public boolean hasMore() {
            return Page.isValid(next);
        }
    }

    public static SearchPage search(String query) throws Exception {
        return search(query, "all");
    }

    public static SearchPage search(String query, String filter) throws Exception {
        StreamingService s = yt();
        SearchQueryHandler h = s.getSearchQHFactory()
                .fromQuery(query, Collections.singletonList(filter), "");
        SearchInfo info = SearchInfo.getInfo(s, h);
        return new SearchPage(convert(info.getRelatedItems()), h, info.getNextPage());
    }

    public static SearchPage more(SearchPage prev) throws Exception {
        ListExtractor.InfoItemsPage<InfoItem> p = SearchInfo.getMoreItems(yt(), prev.handler, prev.next);
        return new SearchPage(convert(p.getItems()), prev.handler, p.getNextPage());
    }

    /** Paylasilan bir YouTube linki: {"v", videoId}, {"p", listeUrl} ya da null. */
    public static String[] parseLink(String url) {
        try {
            StreamingService s = yt();
            StreamingService.LinkType type = s.getLinkTypeByUrl(url);
            if (type == StreamingService.LinkType.STREAM) {
                return new String[]{"v", s.getStreamLHFactory().getId(url)};
            }
            if (type == StreamingService.LinkType.PLAYLIST) {
                return new String[]{"p", s.getPlaylistLHFactory().fromUrl(url).getUrl()};
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static List<String> suggestions(String query) throws Exception {
        return yt().getSuggestionExtractor().suggestionList(query);
    }

    private static List<Entry> convert(List<? extends InfoItem> items) {
        List<Entry> out = new ArrayList<>();
        for (InfoItem it : items) {
            if (it instanceof StreamInfoItem) {
                Track t = toTrack((StreamInfoItem) it);
                if (t == null) continue;
                Entry e = new Entry();
                e.track = t;
                out.add(e);
            } else if (it instanceof PlaylistInfoItem) {
                PlaylistInfoItem p = (PlaylistInfoItem) it;
                PlaylistRef r = new PlaylistRef();
                r.url = p.getUrl();
                r.title = p.getName();
                r.uploader = p.getUploaderName();
                r.count = p.getStreamCount();
                r.thumb = pickThumb(p.getThumbnails());
                Entry e = new Entry();
                e.playlist = r;
                out.add(e);
            } else if (it instanceof ChannelInfoItem) {
                ChannelInfoItem c = (ChannelInfoItem) it;
                ArtistRef a = new ArtistRef();
                a.url = c.getUrl();
                a.name = c.getName();
                a.subscribers = c.getSubscriberCount();
                a.avatar = pickThumb(c.getThumbnails());
                Entry e = new Entry();
                e.artist = a;
                out.add(e);
            }
        }
        return out;
    }

    /** Canli yayinlari ve Shorts'u atlar. */
    static Track toTrack(StreamInfoItem s) {
        if (s.getStreamType() == StreamType.LIVE_STREAM
                || s.getStreamType() == StreamType.AUDIO_LIVE_STREAM) return null;
        if (s.isShortFormContent()) return null;
        String id;
        try {
            id = ServiceList.YouTube.getStreamLHFactory().getId(s.getUrl());
        } catch (Exception e) {
            return null;
        }
        Track t = new Track(id, s.getName(), s.getUploaderName(), s.getDuration());
        t.artistUrl = s.getUploaderUrl();
        return t;
    }

    static List<Track> tracksOf(List<? extends InfoItem> items) {
        List<Track> out = new ArrayList<>();
        for (InfoItem it : items) {
            if (it instanceof StreamInfoItem) {
                Track t = toTrack((StreamInfoItem) it);
                if (t != null && (t.duration <= 0 || t.duration < 4 * 3600)) out.add(t);
            }
        }
        return out;
    }

    /* ---------------------------------------------------------- sanatci */

    public static final class ArtistPage {
        public String name, avatar, banner, url;
        public long subscribers = -1;
        public final List<Track> tracks = new ArrayList<>();
        ListLinkHandler tab;
        Page next;

        public boolean hasMore() {
            return tab != null && Page.isValid(next);
        }
    }

    public static ArtistPage artist(String url) throws Exception {
        StreamingService s = yt();
        ChannelInfo info = ChannelInfo.getInfo(s, url);
        ArtistPage p = new ArtistPage();
        p.url = url;
        p.name = info.getName();
        p.avatar = pickThumb(info.getAvatars());
        p.banner = pickThumb(info.getBanners());
        p.subscribers = info.getSubscriberCount();
        for (ListLinkHandler tab : info.getTabs()) {
            if (tab.getContentFilters().contains(ChannelTabs.VIDEOS)) {
                p.tab = tab;
                break;
            }
        }
        if (p.tab != null) {
            ChannelTabInfo ti = ChannelTabInfo.getInfo(s, p.tab);
            p.tracks.addAll(tracksOf(ti.getRelatedItems()));
            p.next = ti.getNextPage();
        }
        return p;
    }

    public static void artistMore(ArtistPage p) throws Exception {
        ListExtractor.InfoItemsPage<InfoItem> page = ChannelTabInfo.getMoreItems(yt(), p.tab, p.next);
        p.tracks.addAll(tracksOf(page.getItems()));
        p.next = page.getNextPage();
    }

    /** Bu sarkiya benzeyen sarkilar (YouTube'un "sonraki" onerileri). */
    public static List<Track> related(String videoId) throws Exception {
        StreamInfo info = StreamInfo.getInfo(yt(), "https://www.youtube.com/watch?v=" + videoId);
        return tracksOf(info.getRelatedItems());
    }

    static String pickThumb(List<Image> images) {
        String best = null;
        int bestScore = Integer.MAX_VALUE;
        for (Image i : images) {
            int w = i.getWidth() > 0 ? i.getWidth() : 320;
            int score = Math.abs(w - 400);
            if (score < bestScore) {
                bestScore = score;
                best = i.getUrl();
            }
        }
        return best;
    }

    /* ------------------------------------------------------- oynatma listeleri */

    public static final class PlaylistPage {
        public String title, uploader, thumb;
        public final List<Track> tracks = new ArrayList<>();
        String url;
        Page next;

        public boolean hasMore() {
            return Page.isValid(next);
        }
    }

    public static PlaylistPage playlist(String url) throws Exception {
        PlaylistInfo info = PlaylistInfo.getInfo(yt(), url);
        PlaylistPage p = new PlaylistPage();
        p.url = url;
        p.title = info.getName();
        p.uploader = info.getUploaderName();
        p.thumb = pickThumb(info.getThumbnails());
        for (StreamInfoItem s : info.getRelatedItems()) {
            Track t = toTrack(s);
            if (t != null) p.tracks.add(t);
        }
        p.next = info.getNextPage();
        return p;
    }

    /** Listenin sonraki sayfasini {@code p}'ye ekler. */
    public static void playlistMore(PlaylistPage p) throws Exception {
        ListExtractor.InfoItemsPage<StreamInfoItem> page =
                PlaylistInfo.getMoreItems(yt(), p.url, p.next);
        for (StreamInfoItem s : page.getItems()) {
            Track t = toTrack(s);
            if (t != null) p.tracks.add(t);
        }
        p.next = page.getNextPage();
    }

    /** Listenin tamamini (en fazla {@code max} parca) getirir. */
    public static PlaylistPage playlistAll(String url, int max) throws Exception {
        PlaylistPage p = playlist(url);
        while (p.hasMore() && p.tracks.size() < max) playlistMore(p);
        return p;
    }

    /* ------------------------------------------------------------- ses akisi */

    /** Bir videonun ses akisi. */
    public static final class Audio {
        public String videoId;
        public String url;
        public long length = -1;
        public String mime;
        public String ext;
        public int bitrate;
        public long resolvedAt;
        public Track info;
        public List<Track> related = new ArrayList<>();
    }

    public static Audio resolve(String videoId) throws Exception {
        return resolve(videoId, false);
    }

    /** {@code alt} true ise M4A yerine diger bicim (genelde WebM/Opus) tercih edilir. */
    public static Audio resolve(String videoId, boolean alt) throws Exception {
        return resolve(videoId, alt, false);
    }

    /** {@code low}: veri tasarrufu (en dusuk bit hizi). */
    public static Audio resolve(String videoId, boolean alt, boolean low) throws Exception {
        StreamInfo info = StreamInfo.getInfo(yt(), "https://www.youtube.com/watch?v=" + videoId);
        if (info.getStreamType() == StreamType.LIVE_STREAM
                || info.getStreamType() == StreamType.AUDIO_LIVE_STREAM) {
            throw new Exception("Canli yayinlar desteklenmiyor");
        }
        AudioStream best = pick(info.getAudioStreams(), true, !alt, low);
        if (best == null) best = pick(info.getAudioStreams(), false, !alt, low);
        if (best == null) throw new Exception("Bu video icin ses bulunamadi");

        Audio a = new Audio();
        a.videoId = videoId;
        a.url = best.getContent();
        a.length = best.getItagItem() != null ? best.getItagItem().getContentLength() : -1;
        MediaFormat f = best.getFormat();
        a.mime = f != null ? f.getMimeType() : "audio/mp4";
        a.ext = f == MediaFormat.M4A ? "m4a" : (f != null ? f.getSuffix() : "m4a");
        a.bitrate = best.getAverageBitrate();
        a.resolvedAt = System.currentTimeMillis();
        a.info = new Track(videoId, info.getName(), info.getUploaderName(), info.getDuration());
        a.info.artistUrl = info.getUploaderUrl();
        try {
            a.related = tracksOf(info.getRelatedItems());
        } catch (Exception ignored) {
        }
        return a;
    }

    private static AudioStream pick(List<AudioStream> list, boolean strict, boolean preferM4a, boolean low) {
        AudioStream best = null;
        int bestScore = Integer.MIN_VALUE;
        for (AudioStream s : list) {
            if (!s.isUrl() || s.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
            AudioTrackType tt = s.getAudioTrackType();
            if (strict && tt != null && tt != AudioTrackType.ORIGINAL) continue;
            int score = low ? 500 - s.getAverageBitrate() : s.getAverageBitrate();
            boolean m4a = s.getFormat() == MediaFormat.M4A;
            if (m4a == preferM4a) score += 1000; // M4A en uyumlu bicim
            if (tt == AudioTrackType.ORIGINAL) score += 10000;
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }
}
