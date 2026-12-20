package ua.play.tv.data.tmdb

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * TMDB API v3. Параметри api_key і language додає OkHttp-інтерцептор (див. AppContainer).
 */
interface TmdbApi {

    @GET("trending/{type}/week")
    suspend fun trending(@Path("type") type: String, @Query("page") page: Int): TmdbPage

    @GET("movie/now_playing")
    suspend fun nowPlaying(@Query("page") page: Int, @Query("region") region: String = "UA"): TmdbPage

    @GET("tv/on_the_air")
    suspend fun onTheAir(@Query("page") page: Int): TmdbPage

    @GET("movie/popular")
    suspend fun popularMovies(@Query("page") page: Int): TmdbPage

    @GET("tv/popular")
    suspend fun popularTv(@Query("page") page: Int): TmdbPage

    @GET("discover/{type}")
    suspend fun discover(
        @Path("type") type: String,
        @Query("page") page: Int,
        @Query("with_genres") genres: String?,
        @Query("sort_by") sortBy: String,
        @Query("vote_count.gte") minVotes: Int?,
        @Query("primary_release_date.lte") movieDateLte: String?,
        @Query("first_air_date.lte") tvDateLte: String?,
    ): TmdbPage

    @GET("search/multi")
    suspend fun searchMulti(@Query("query") query: String, @Query("page") page: Int): TmdbPage

    @GET("movie/{id}")
    suspend fun movieDetails(
        @Path("id") id: Int,
        @Query("append_to_response") append: String = "credits,similar,external_ids",
    ): TmdbDetails

    @GET("tv/{id}")
    suspend fun tvDetails(
        @Path("id") id: Int,
        @Query("append_to_response") append: String = "credits,similar,external_ids",
    ): TmdbDetails

    @GET("tv/{id}/season/{season}")
    suspend fun season(@Path("id") id: Int, @Path("season") season: Int): TmdbSeasonDetails
}
