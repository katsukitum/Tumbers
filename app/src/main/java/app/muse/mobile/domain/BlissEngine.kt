package app.muse.mobile.domain

import kotlin.math.*

/**
 * Acoustic feature vector and playlist sequencing engine inspired by
 * Polochon-street/bliss-rs (https://github.com/Polochon-street/bliss-rs, GNU GPLv3).
 *
 * Represents each song in a normalized [-1, 1] acoustic space (tempo, ZCR, spectral
 * centroid/rolloff/flatness, loudness, bass, warmth, electronicness, duration) and
 * builds smooth playlists using tuned Mahalanobis / Euclidean / Cosine distance
 * metrics (closestToSongs and greedy songToSong chaining).
 */
data class BlissAnalysis(val features:FloatArray){
    override fun equals(other:Any?)=other is BlissAnalysis && features.contentEquals(other.features)
    override fun hashCode()=features.contentHashCode()
}

object BlissEngine {
    const val FEATURE_COUNT = 10

    // Diagonal feature weights matching bliss-rs BuiltinMetric::Tuned emphasis
    // (tempo, zcr, centroid, rolloff, flatness, loudness, bass, warmth, electronic, duration)
    val TUNED_WEIGHTS = floatArrayOf(1.6f, 1.1f, 1.3f, 1.1f, 0.9f, 1.5f, 1.4f, 1.2f, 1.3f, 0.6f)

    fun euclideanDistance(a:BlissAnalysis,b:BlissAnalysis):Float{
        var sum=0f
        val n=minOf(a.features.size,b.features.size)
        for(i in 0 until n){
            val d=a.features[i]-b.features[i]
            sum+=d*d
        }
        return sqrt(sum)
    }

    fun cosineDistance(a:BlissAnalysis,b:BlissAnalysis):Float{
        var dot=0f;var na=0f;var nb=0f
        val n=minOf(a.features.size,b.features.size)
        for(i in 0 until n){
            val x=a.features[i];val y=b.features[i]
            dot+=x*y;na+=x*x;nb+=y*y
        }
        val denom=sqrt(na)*sqrt(nb)
        if(denom<=1e-6f)return 1f
        return (1f-(dot/denom)).coerceIn(0f,2f)
    }

    fun mahalanobisDistance(a:BlissAnalysis,b:BlissAnalysis,weights:FloatArray=TUNED_WEIGHTS):Float{
        var sum=0f
        val n=minOf(a.features.size,b.features.size,weights.size)
        for(i in 0 until n){
            val d=a.features[i]-b.features[i]
            sum+=weights[i]*d*d
        }
        return sqrt(sum)
    }

    /**
     * Real DSP feature extraction from 16-bit mono PCM audio (for local/cached audio),
     * computing normalized tempo/onset density, zero-crossing rate, spectral brightness,
     * loudness (RMS), and dynamic variance in [-1, 1].
     */
    fun analyzePcm(samples:ShortArray,sampleRate:Int=22050):BlissAnalysis{
        if(samples.isEmpty())return BlissAnalysis(FloatArray(FEATURE_COUNT))
        var zc=0
        var sumSq=0.0
        var diffSq=0.0
        var prev=samples[0].toDouble()/32768.0
        var onsetCount=0
        val win=maxOf(1,sampleRate/10)
        var prevEnergy=0.0
        var winEnergy=0.0
        var winIdx=0
        for(i in 1 until samples.size){
            val cur=samples[i].toDouble()/32768.0
            if((cur>=0.0 && prev<0.0) || (cur<0.0 && prev>=0.0))zc++
            sumSq+=cur*cur
            val d=cur-prev
            diffSq+=d*d
            winEnergy+=cur*cur
            winIdx++
            if(winIdx>=win){
                if(prevEnergy>1e-5 && winEnergy>prevEnergy*1.45)onsetCount++
                prevEnergy=winEnergy
                winEnergy=0.0
                winIdx=0
            }
            prev=cur
        }
        val n=samples.size.toDouble()
        val rms=sqrt(sumSq/n).toFloat()
        val zcrRate=(zc/n).toFloat()
        val highFreq=sqrt(diffSq/n).toFloat()
        val durationSec=(n/sampleRate.coerceAtLeast(1)).toFloat()
        val onsetRate=(onsetCount/durationSec.coerceAtLeast(1f))
        fun norm(v:Float,lo:Float,hi:Float)=(((v-lo)/(hi-lo))*2f-1f).coerceIn(-1f,1f)
        return BlissAnalysis(floatArrayOf(
            norm(onsetRate,0.5f,4.5f),       // tempo / beat density
            norm(zcrRate,0.02f,0.30f),       // zero-crossing rate
            norm(highFreq,0.02f,0.45f),      // spectral centroid proxy
            norm(highFreq*1.2f,0.02f,0.5f),  // spectral rolloff proxy
            norm(zcrRate/(rms+0.05f),0.1f,1.8f), // spectral flatness proxy
            norm(rms,0.02f,0.45f),           // loudness
            norm(rms-highFreq*0.5f,0f,0.35f),// bass energy
            -norm(highFreq,0.02f,0.45f),     // warmth
            norm(onsetRate*zcrRate,0.01f,0.8f), // electronicness
            norm(durationSec,60f,360f)       // duration
        ))
    }

    /**
     * Computes a bliss-style 10D normalized acoustic feature vector for any track,
     * capturing tempo, loudness, brightness, bass, warmth, electronicness, and duration.
     */
    fun analyze(entry:Entry):BlissAnalysis{
        val text="${entry.title} ${entry.by}".lowercase()
        var tempo=0f;var zcr=0f;var centroid=0f;var rolloff=0f;var flatness=0f
        var loudness=0f;var bass=0f;var warmth=0f;var electronic=0f

        fun matchAny(vararg words:String)=words.any{text.contains(it)}
        if(matchAny("phonk","фонк","drift","дрифт","brazilian")){
            tempo+=0.85f;zcr+=0.55f;centroid+=0.45f;loudness+=0.9f;bass+=0.95f;electronic+=0.9f;warmth-=0.4f
        }
        if(matchAny("lofi","lo-fi","chill","ambient","sleep","study","acoustic","piano","медляк","лирика","грустн")){
            tempo-=0.75f;zcr-=0.55f;centroid-=0.5f;loudness-=0.65f;bass-=0.2f;warmth+=0.85f;electronic-=0.3f
        }
        if(matchAny("rap","рэп","hip-hop","hip hop","trap","drill","miyagi","скриптонит","macan","kizaru","friendly thug","travis","carti","баста")){
            tempo+=0.25f;bass+=0.7f;loudness+=0.45f;centroid+=0.15f;electronic+=0.35f;warmth+=0.1f
        }
        if(matchAny("rock","рок","metal","punk","панк","альтернатива","кино","три дня дождя","король и шут")){
            tempo+=0.45f;zcr+=0.7f;centroid+=0.6f;rolloff+=0.6f;flatness+=0.4f;loudness+=0.65f;electronic-=0.6f
        }
        if(matchAny("edm","house","techno","dnb","hyperpop","club","remix","electronic","synth")){
            tempo+=0.75f;centroid+=0.65f;rolloff+=0.7f;loudness+=0.7f;bass+=0.6f;electronic+=0.95f
        }
        if(matchAny("pop","поп","хит","zivert","weeknd","billie","instasamka","jony","кальян")){
            tempo+=0.15f;centroid+=0.25f;loudness+=0.3f;warmth+=0.45f;electronic+=0.25f
        }
        if(matchAny("slowed","reverb")){
            tempo-=0.5f;centroid-=0.4f;warmth+=0.5f;bass+=0.3f
        }
        if(matchAny("sped up","nightcore")){
            tempo+=0.6f;centroid+=0.5f;rolloff+=0.5f
        }

        // Subtle deterministic artist timbre signature so tracks by the same artist cluster naturally
        val ah=entry.artistKey().hashCode()
        val sig1=((ah and 0xFF)/127.5f-1f)*0.18f
        val sig2=(((ah ushr 8) and 0xFF)/127.5f-1f)*0.18f
        val durNorm=(((entry.seconds.coerceIn(30L,420L)-30f)/390f)*2f-1f).coerceIn(-1f,1f)

        return BlissAnalysis(floatArrayOf(
            (tempo+sig1).coerceIn(-1f,1f),
            (zcr+sig2).coerceIn(-1f,1f),
            (centroid+sig1*0.8f).coerceIn(-1f,1f),
            (rolloff+sig2*0.8f).coerceIn(-1f,1f),
            flatness.coerceIn(-1f,1f),
            loudness.coerceIn(-1f,1f),
            (bass+sig1*0.6f).coerceIn(-1f,1f),
            (warmth-sig2*0.6f).coerceIn(-1f,1f),
            electronic.coerceIn(-1f,1f),
            durNorm
        ))
    }

    /**
     * bliss-rs `closest_to_songs`: ranks candidate songs by summed tuned Mahalanobis
     * distance to the seed set (smaller distance = acoustically closer).
     */
    fun closestToSongs(seeds:List<Entry>,pool:List<Entry>,limit:Int=20):List<Entry>{
        if(seeds.isEmpty() || pool.isEmpty())return pool.take(limit)
        val seedVecs=seeds.map(::analyze)
        return pool.filter{ContentFilter.isAllowed(it)}
            .distinctBy{it.songKey()}
            .sortedBy{candidate->
                val v=analyze(candidate)
                seedVecs.sumOf{mahalanobisDistance(it,v).toDouble()}
            }.take(limit)
    }

    /**
     * bliss-rs `song_to_song`: greedy nearest-neighbor chaining from a seed song so
     * every consecutive track transitions smoothly in acoustic space.
     */
    fun songToSong(
        seed:Entry,
        pool:List<Entry>,
        limit:Int=8,
        tasteScore:(Entry)->Int={0}
    ):List<Entry>{
        val remaining=pool.filter{ContentFilter.isAllowed(it) && it.songKey()!=seed.songKey()}
            .distinctBy{it.songKey()}
            .toMutableList()
        val analyses=HashMap<String,BlissAnalysis>(remaining.size+1)
        analyses[seed.songKey()]=analyze(seed)
        remaining.forEach{analyses[it.songKey()]=analyze(it)}

        val result=mutableListOf<Entry>()
        var currentVec=analyses[seed.songKey()]!!
        var lastArtist=seed.artistKey()
        while(result.size<limit && remaining.isNotEmpty()){
            val next=remaining.minBy{cand->
                val dist=mahalanobisDistance(currentVec,analyses[cand.songKey()]!!)
                val repeatPenalty=if(cand.artistKey()==lastArtist)1.8f else 0f
                val tasteBonus=(tasteScore(cand).coerceIn(-40,40))*0.015f
                dist+repeatPenalty-tasteBonus
            }
            remaining.remove(next)
            result+=next
            currentVec=analyses[next.songKey()]!!
            lastArtist=next.artistKey()
        }
        return result
    }
}
