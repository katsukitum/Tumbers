@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.muse.mobile.playback

import android.os.Handler
import android.os.Looper
import androidx.media3.common.*
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.*
import androidx.media3.exoplayer.upstream.Allocator
import app.muse.mobile.domain.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.android.asCoroutineDispatcher

/** Choose the parser AFTER URL resolution; opaque URIs cannot identify a manifest. */
internal class LazyAudioFactory(
    private val cache:java.io.File,
    private val catalog:Catalog,
    private val delegate:DefaultMediaSourceFactory
):MediaSource.Factory by delegate {
    override fun createMediaSource(mediaItem:MediaItem):MediaSource {
        val copy=offlinePath(cache,mediaItem.mediaId)
        if(copy.isFile)return delegate.createMediaSource(mediaItem.buildUpon().setUri(android.net.Uri.fromFile(copy)).build())
        val uri=requireNotNull(mediaItem.localConfiguration).uri
        if(uri.scheme=="content")return delegate.createMediaSource(mediaItem)
        return LazyAudioSource(mediaItem,catalog,delegate)
    }
}

internal fun Delivery.mime():String?=when(this){
    Delivery.HLS->MimeTypes.APPLICATION_M3U8
    Delivery.DASH->MimeTypes.APPLICATION_MPD
    Delivery.PROGRESSIVE_HTTP->null
}

internal val preferred=java.util.concurrent.ConcurrentHashMap<String,String>()

private class LazyAudioSource(
    private val logical:MediaItem,
    private val catalog:Catalog,
    private val delegate:DefaultMediaSourceFactory
):CompositeMediaSource<Unit>(){
    private var child:MediaSource?=null
    private var resolving:Job?=null
    private var failure:IOException?=null
    override fun getMediaItem()=logical
    override fun isSingleWindow()=true

    override fun prepareSourceInternal(listener:TransferListener?){
        super.prepareSourceInternal(listener)
        failure=null
        val playback=Handler(checkNotNull(Looper.myLooper())).asCoroutineDispatcher()
        resolving=CoroutineScope(playback).launch {
            try {
                val song=logical.entry()
                val query=Matching.query(song)
                val first=if(song.source==Source.YouTube && query.isNotBlank() &&
                    logical.mediaMetadata.extras?.getBoolean("direct")!=true){
                    try{Matching.fallback(song,catalog.soundCloud(query))}
                    catch(x:CancellationException){throw x}catch(_:Exception){null}
                }else null
                ensureActive()
                val link=withContext(Dispatchers.IO){
                    val candidate=first?.let{
                        try{catalog.resolve(it.url)}catch(_:IOException){null}
                    }
                    if(candidate!=null){
                        preferred[song.url]=first.url
                        candidate
                    }else{
                        preferred.remove(song.url)
                        catalog.resolve(song.url)
                    }
                }
                ensureActive()
                val playable=logical.buildUpon().setUri(link.url).setMimeType(link.delivery.mime()).build()
                val source=delegate.createMediaSource(playable)
                child=source
                prepareChildSource(Unit,source)
            }catch(cancel:CancellationException){throw cancel}
            catch(e:Exception){failure=IOException(e.explain(),e)}
        }
    }

    override fun onChildSourceInfoRefreshed(id:Unit,mediaSource:MediaSource,newTimeline:Timeline){
        // Keep the durable URI in the session, including after a retry.
        refreshSourceInfo(object:ForwardingTimeline(newTimeline){
            override fun getWindow(index:Int,window:Timeline.Window,projectionUs:Long):Timeline.Window =
                super.getWindow(index,window,projectionUs).apply{mediaItem=logical}
        })
    }
    override fun maybeThrowSourceInfoRefreshError(){
        failure?.let{throw it}
        super.maybeThrowSourceInfoRefreshError()
    }
    override fun createPeriod(id:MediaSource.MediaPeriodId,allocator:Allocator,startPositionUs:Long):MediaPeriod =
        checkNotNull(child).createPeriod(id,allocator,startPositionUs)
    override fun releasePeriod(mediaPeriod:MediaPeriod){checkNotNull(child).releasePeriod(mediaPeriod)}
    override fun releaseSourceInternal(){
        resolving?.cancel()
        preferred.remove(logical.mediaId)
        super.releaseSourceInternal()
        child=null
        failure=null
    }
}
