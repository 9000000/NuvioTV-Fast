package com.nuvio.tv.ui.dpad.screens.detail

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.target.ImageViewTarget
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.isSeriesLikeType
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.isSeriesLikeType
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.core.DpadRowStateRegistry
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.DetailChildHostCapable
import com.nuvio.tv.ui.dpad.navigation.DpadFragmentRegistry
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.pool.DpadPoolManager
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvChoiceItem
import com.nuvio.tv.ui.dpad.widgets.TvChoiceListDialog
import com.nuvio.tv.ui.dpad.widgets.TvErrorStateView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.dpad.widgets.pillDrawable
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.detail.MetaDetailsEvent
import com.nuvio.tv.ui.screens.detail.MetaDetailsUiState
import com.nuvio.tv.ui.screens.detail.MetaDetailsViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Pure Android View + Nested [DpadVerticalRecyclerView] Meta Details Screen.
 * Replaces `MetaDetailsScreen.kt` (4,587 LOC) + all `Leanback*Section.kt` files with zero Compose
 * and zero Leanback grids, plus native `childFragmentManager` nested details up to depth 8.
 */
@AndroidEntryPoint
class DpadMetaDetailsFragment : Fragment(), DetailChildHostCapable {

    private val viewModel: MetaDetailsViewModel by viewModels()

    @Inject
    lateinit var themeController: NativeThemeController

    private val sharedPool by lazy { DpadPoolManager.createDetailSharedPool() }
    private val stateRegistry = DpadRowStateRegistry()

    private var rootFrame: FrameLayout? = null
    private var backdropImage: ImageView? = null
    private var scrimView: View? = null
    private var sectionsRecycler: DpadVerticalRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var errorView: TvErrorStateView? = null
    private val childHostContainerId = View.generateViewId()

    private var sectionsAdapter: DetailSectionsAdapter? = null
    private var currentBackdropUrl: String? = null
    private var latestState: MetaDetailsUiState = MetaDetailsUiState()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        stateRegistry.restoreFromBundle(savedInstanceState, "detail_dpad")
        val ctx = requireContext()

        val root = FrameLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }
        rootFrame = root

        val backdrop = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        backdropImage = backdrop
        root.addView(backdrop)

        val scrim = View(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        scrimView = scrim
        root.addView(scrim)

        val recycler = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            configureVerticalLayout(
                topKeylinePx = ctx.dp(32),
                paddingBottomPx = ctx.dp(64),
                itemSpacingPx = ctx.dp(18)
            )
            onNavigateBack = {
                if (!popChildDetail()) requireAppNavigator().popBackStack()
                true
            }
        }
        sectionsRecycler = recycler
        root.addView(recycler)

        val loading = TvLoadingIndicatorView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            visibility = View.GONE
        }
        loadingView = loading
        root.addView(loading)

        val error = TvErrorStateView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        errorView = error
        root.addView(error)

        val childHost = FrameLayout(ctx).apply {
            id = childHostContainerId
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(childHost)

        val adapter = DetailSectionsAdapter()
        sectionsAdapter = adapter
        recycler.adapter = adapter

        arguments?.getString("heroBackdropUrl")?.takeIf { it.isNotBlank() }?.let { seedBackdrop(it) }
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { tokens ->
                        applyTheme(tokens)
                    }
                }
                launch {
                    viewModel.uiState.collect { ui ->
                        latestState = ui
                        renderState(ui)
                    }
                }
            }
        }
    }

    override fun onPause() {
        viewModel.onEvent(MetaDetailsEvent.OnLifecyclePause)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        stateRegistry.saveToBundle(outState, "detail_dpad")
    }

    override fun onDestroyView() {
        sectionsRecycler?.adapter = null
        rootFrame = null
        backdropImage = null
        scrimView = null
        sectionsRecycler = null
        loadingView = null
        errorView = null
        super.onDestroyView()
    }

    override fun pushChildDetail(destination: NavDestination) {
        if (childFragmentManager.backStackEntryCount >= MAX_NESTED_DETAIL_DEPTH) {
            childFragmentManager.popBackStackImmediate()
        }
        val frag = DpadFragmentRegistry.createFragment(destination)
        childFragmentManager.commit {
            setReorderingAllowed(true)
            replace(childHostContainerId, frag, destination.routeKey)
            addToBackStack(destination.routeKey)
        }
    }

    override fun popChildDetail(): Boolean {
        if (childFragmentManager.backStackEntryCount > 0) {
            childFragmentManager.popBackStackImmediate()
            sectionsRecycler?.post { sectionsRecycler?.requestFocus() }
            return true
        }
        return false
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootFrame?.setBackgroundColor(tokens.background)
        val bg = tokens.background
        scrimView?.background = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(bg, (bg and 0x00FFFFFF) or 0xD8000000.toInt(), (bg and 0x00FFFFFF) or 0x66000000)
        )
        loadingView?.applyTheme(tokens)
    }

    private fun seedBackdrop(url: String) {
        if (currentBackdropUrl == url) return
        currentBackdropUrl = url
        val iv = backdropImage ?: return
        val req = ImageRequest.Builder(iv.context)
            .data(url)
            .crossfade(if (themeController.tokens.value.animationsEnabled) 220 else 0)
            .target(ImageViewTarget(iv))
            .build()
        iv.context.imageLoader.enqueue(req)
    }

    private fun renderState(ui: MetaDetailsUiState) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        ui.userMessage?.let { msg ->
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            viewModel.onEvent(MetaDetailsEvent.OnClearMessage)
        }

        val meta = ui.meta
        if (ui.error != null && meta == null) {
            loadingView?.visibility = View.GONE
            errorView?.visibility = View.VISIBLE
            errorView?.bind(
                title = ctx.getString(R.string.web_status_error),
                message = ui.error,
                retryLabel = ctx.getString(R.string.action_retry),
                tokens = tokens,
                onRetry = { viewModel.onEvent(MetaDetailsEvent.OnRetry) }
            )
            return
        }
        errorView?.visibility = View.GONE
        loadingView?.visibility = if (ui.isLoading && meta == null) View.VISIBLE else View.GONE
        if (meta == null) return

        (meta.backdropUrl ?: meta.poster)?.takeIf { it.isNotBlank() }?.let { seedBackdrop(it) }

        val sections = buildList<DetailSection> {
            add(DetailSection.Hero(meta, ui))
            if (ui.seasons.isNotEmpty()) {
                add(DetailSection.Seasons(ui.seasons, ui.selectedSeason))
            }
            if (ui.episodesForSeason.isNotEmpty()) {
                add(DetailSection.Episodes(meta, ui.episodesForSeason, ui))
            }
            val cast = meta.castMembers.ifEmpty {
                meta.cast.mapIndexed { idx, name -> MetaCastMember(name = name, tmdbId = null) }
            }
            if (cast.isNotEmpty()) {
                add(DetailSection.Cast(cast))
            }
            if (ui.collection.isNotEmpty()) {
                add(DetailSection.PosterRow("collection", ui.collectionName ?: ctx.getString(R.string.web_badge_collection), ui.collection))
            }
            if (ui.moreLikeThis.isNotEmpty()) {
                add(DetailSection.PosterRow("more_like_this", ctx.getString(R.string.detail_tab_more_like_this), ui.moreLikeThis))
            }
        }
        sectionsAdapter?.submitSections(sections)
    }

    private fun launchPlay(
        meta: Meta,
        episode: Video? = null,
        manualSelection: Boolean = false,
        startFromBeginning: Boolean = false
    ) {
        val next = latestState.nextToWatch
        val videoId = episode?.id ?: next?.nextVideoId ?: meta.id
        val season = episode?.season ?: next?.nextSeason
        val epNum = episode?.episode ?: next?.nextEpisode
        val epTitle = episode?.title
        requireAppNavigator().navigate(
            NavDestination.Stream(
                videoId = videoId,
                contentType = meta.apiType,
                title = meta.name,
                poster = meta.poster,
                backdrop = meta.backdropUrl,
                logo = meta.logo,
                season = season,
                episode = epNum,
                episodeName = epTitle,
                genres = meta.genres.joinToString(", ").takeIf { it.isNotBlank() },
                year = meta.releaseInfo,
                contentId = meta.id,
                contentName = meta.name,
                manualSelection = manualSelection,
                returnToDetailOnBack = isSeriesLikeType(meta.apiType),
                startFromBeginning = startFromBeginning
            )
        )
    }

    private fun showEpisodeOptions(meta: Meta, video: Video) {
        val ctx = context ?: return
        val nav = requireAppNavigator()
        val tokens = themeController.tokens.value
        val s = video.season
        val e = video.episode
        val isWatched = s != null && e != null && latestState.watchedEpisodes.contains(s to e)
        val choices = buildList {
            add(TvChoiceItem("play", ctx.getString(R.string.hero_play)))
            add(TvChoiceItem("manual", ctx.getString(R.string.play_manually)))
            add(
                TvChoiceItem(
                    "watched",
                    if (isWatched) ctx.getString(R.string.hero_mark_unwatched) else ctx.getString(R.string.hero_mark_watched)
                )
            )
        }
        lateinit var dialog: View
        dialog = TvChoiceListDialog.buildView(
            context = ctx,
            title = video.title,
            items = choices,
            tokens = tokens,
            onSelect = { item ->
                nav.dismissModalOverlay(dialog)
                when (item.id) {
                    "play" -> launchPlay(meta, episode = video)
                    "manual" -> launchPlay(meta, episode = video, manualSelection = true)
                    "watched" -> viewModel.onEvent(MetaDetailsEvent.OnToggleEpisodeWatched(video))
                }
            },
            onDismiss = { nav.dismissModalOverlay(dialog) }
        )
        nav.showModalOverlay(dialog)
    }

    private sealed interface DetailSection {
        val id: String
        data class Hero(val meta: Meta, val ui: MetaDetailsUiState) : DetailSection {
            override val id = "hero"
        }
        data class Seasons(val seasons: List<Int>, val selectedSeason: Int) : DetailSection {
            override val id = "seasons"
        }
        data class Episodes(val meta: Meta, val episodes: List<Video>, val ui: MetaDetailsUiState) : DetailSection {
            override val id = "episodes"
        }
        data class Cast(val members: List<MetaCastMember>) : DetailSection {
            override val id = "cast"
        }
        data class PosterRow(val key: String, val title: String, val items: List<MetaPreview>) : DetailSection {
            override val id = "row_$key"
        }
    }

    private inner class DetailSectionsAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var sections: List<DetailSection> = emptyList()

        fun submitSections(newSections: List<DetailSection>) {
            sections = newSections
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = sections.size

        override fun getItemViewType(position: Int): Int = when (sections[position]) {
            is DetailSection.Hero -> R.id.vt_dpad_detail_hero
            is DetailSection.Seasons -> R.id.vt_dpad_detail_seasons
            else -> R.id.vt_dpad_row_section
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            return when (viewType) {
                R.id.vt_dpad_detail_hero -> HeroViewHolder(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPaddingRelative(dp(56), dp(48), dp(56), dp(16))
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                })
                R.id.vt_dpad_detail_seasons -> SeasonsViewHolder(DpadRowRecyclerView(ctx).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(56)
                    )
                    configureAlignmentAndSpacing(
                        startPaddingPx = dp(56),
                        endPaddingPx = dp(56),
                        verticalPaddingPx = dp(6),
                        itemSpacingPx = dp(10)
                    )
                })
                else -> MediaRowViewHolder(LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    clipChildren = false
                    clipToPadding = false
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                })
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val section = sections[position]) {
                is DetailSection.Hero -> (holder as HeroViewHolder).bind(section.meta, section.ui)
                is DetailSection.Seasons -> (holder as SeasonsViewHolder).bind(section.seasons, section.selectedSeason)
                is DetailSection.Episodes -> (holder as MediaRowViewHolder).bindEpisodes(section.meta, section.episodes, section.ui)
                is DetailSection.Cast -> (holder as MediaRowViewHolder).bindCast(section.members)
                is DetailSection.PosterRow -> (holder as MediaRowViewHolder).bindPosters(section.key, section.title, section.items)
            }
        }
    }

    private inner class HeroViewHolder(private val root: LinearLayout) : RecyclerView.ViewHolder(root) {
        private val logoView = ImageView(root.context).apply {
            scaleType = ImageView.ScaleType.FIT_START
            adjustViewBounds = true
            visibility = View.GONE
        }
        private val titleView = TextView(root.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        private val badgesRow = LinearLayout(root.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        private val synopsisView = TextView(root.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dpF(3f), 1f)
        }
        private val actionsRow = LinearLayout(root.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        private val playBtn = TvActionButtonView(root.context).apply { isPrimaryStyle = true }
        private val libraryBtn = TvActionButtonView(root.context)
        private val watchedBtn = TvActionButtonView(root.context)
        private val trailerBtn = TvActionButtonView(root.context)

        init {
            root.addView(logoView, LinearLayout.LayoutParams(root.dp(380), root.dp(92)).apply {
                bottomMargin = root.dp(10)
            })
            root.addView(titleView, LinearLayout.LayoutParams(root.dp(720), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = root.dp(8)
            })
            root.addView(badgesRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = root.dp(10)
            })
            root.addView(synopsisView, LinearLayout.LayoutParams(root.dp(660), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = root.dp(18)
            })
            actionsRow.addView(playBtn)
            actionsRow.addView(libraryBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = root.dp(12)
            })
            actionsRow.addView(watchedBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = root.dp(12)
            })
            actionsRow.addView(trailerBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = root.dp(12)
            })
            root.addView(actionsRow)
        }

        fun bind(meta: Meta, ui: MetaDetailsUiState) {
            val ctx = root.context
            val tokens = themeController.tokens.value
            titleView.setTextColor(tokens.textPrimary)
            titleView.applyTvFont(tokens, bold = true)
            synopsisView.setTextColor(tokens.textSecondary)
            synopsisView.applyTvFont(tokens, bold = false)

            val logo = meta.logo?.takeIf { it.isNotBlank() }
            if (logo != null) {
                titleView.visibility = View.GONE
                logoView.visibility = View.VISIBLE
                val req = ImageRequest.Builder(ctx)
                    .data(logo)
                    .target(
                        onSuccess = { img -> logoView.setImageDrawable(img.asDrawable(ctx.resources)) },
                        onError = {
                            logoView.visibility = View.GONE
                            titleView.visibility = View.VISIBLE
                            titleView.text = meta.name
                        }
                    )
                    .build()
                ctx.imageLoader.enqueue(req)
            } else {
                logoView.visibility = View.GONE
                titleView.visibility = View.VISIBLE
                titleView.text = meta.name
            }

            badgesRow.removeAllViews()
            val chips = buildList {
                meta.imdbRating?.let { add("★ %.1f".format(it) to true) }
                meta.releaseInfo?.takeIf { it.isNotBlank() }?.let { add(it to false) }
                meta.runtime?.takeIf { it.isNotBlank() }?.let { add(it to false) }
                meta.genres.take(4).forEach { add(it to false) }
            }
            chips.forEachIndexed { idx, (label, isRating) ->
                val tv = TextView(ctx).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(if (isRating) tokens.rating else tokens.textPrimary)
                    applyTvFont(tokens, bold = isRating)
                    setPaddingRelative(dp(8), dp(3), dp(8), dp(3))
                    background = pillDrawable(if (isRating) 0x33FFD700 else 0x33FFFFFF)
                }
                badgesRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) marginStart = ctx.dp(6)
                })
            }

            synopsisView.text = meta.description.orEmpty()
            synopsisView.visibility = if (meta.description.isNullOrBlank()) View.GONE else View.VISIBLE

            playBtn.applyTheme(tokens)
            playBtn.setIcon(TvIcons.Play)
            playBtn.setLabel(ui.nextToWatch?.displayText ?: ctx.getString(R.string.hero_play))
            playBtn.setOnClickListener { launchPlay(meta) }
            playBtn.setOnLongClickListener {
                launchPlay(meta, manualSelection = true)
                true
            }

            libraryBtn.applyTheme(tokens)
            libraryBtn.setIcon(if (ui.isInLibrary) TvIcons.Bookmark else TvIcons.BookmarkBorder)
            libraryBtn.setLabel(
                if (ui.isInLibrary) ctx.getString(R.string.hero_remove_from_library)
                else ctx.getString(R.string.hero_add_to_library)
            )
            libraryBtn.setOnClickListener { viewModel.onEvent(MetaDetailsEvent.OnToggleLibrary) }
            libraryBtn.setOnLongClickListener {
                viewModel.onEvent(MetaDetailsEvent.OnLibraryLongPress)
                true
            }

            if (isSeriesLikeType(meta.apiType)) {
                watchedBtn.visibility = View.GONE
            } else {
                watchedBtn.visibility = View.VISIBLE
                watchedBtn.applyTheme(tokens)
                watchedBtn.setIcon(if (ui.isMovieWatched) TvIcons.CheckCircle else TvIcons.Check)
                watchedBtn.setLabel(
                    if (ui.isMovieWatched) ctx.getString(R.string.hero_mark_unwatched)
                    else ctx.getString(R.string.hero_mark_watched)
                )
                watchedBtn.setOnClickListener { viewModel.onEvent(MetaDetailsEvent.OnToggleMovieWatched) }
            }

            trailerBtn.visibility = if (ui.trailerButtonEnabled) View.VISIBLE else View.GONE
            trailerBtn.applyTheme(tokens)
            trailerBtn.setIcon(TvIcons.Play)
            trailerBtn.setLabel(ctx.getString(R.string.hero_play_trailer))
            trailerBtn.setOnClickListener { viewModel.onEvent(MetaDetailsEvent.OnTrailerButtonClick) }
        }
    }

    private inner class SeasonsViewHolder(private val row: DpadRowRecyclerView) : RecyclerView.ViewHolder(row) {
        fun bind(seasons: List<Int>, selectedSeason: Int) {
            val tokens = themeController.tokens.value
            row.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount(): Int = seasons.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    return object : RecyclerView.ViewHolder(TvFilterChipView(parent.context)) {}
                }
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val seasonNum = seasons[position]
                    val chip = holder.itemView as TvFilterChipView
                    chip.applyTheme(tokens)
                    chip.isChipSelected = seasonNum == selectedSeason
                    chip.setLabel(
                        if (seasonNum == 0) holder.itemView.context.getString(R.string.episodes_specials)
                        else holder.itemView.context.getString(R.string.episodes_season, seasonNum)
                    )
                    chip.setOnClickListener {
                        viewModel.onEvent(MetaDetailsEvent.OnSeasonSelected(seasonNum))
                    }
                }
            }
            val selIdx = seasons.indexOf(selectedSeason).coerceAtLeast(0)
            row.setSelectedPosition(selIdx)
        }
    }

    private inner class MediaRowViewHolder(root: LinearLayout) : RecyclerView.ViewHolder(root) {
        private val headerView = TextView(root.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPaddingRelative(dp(56), dp(4), dp(56), dp(8))
        }
        private val rowView = DpadRowRecyclerView(root.context).apply {
            setRecycledViewPool(sharedPool)
            configureAlignmentAndSpacing(
                startPaddingPx = dp(56),
                endPaddingPx = dp(56),
                verticalPaddingPx = dp(12),
                itemSpacingPx = dp(14)
            )
        }

        init {
            root.addView(headerView)
            root.addView(rowView)
        }

        fun bindEpisodes(meta: Meta, episodes: List<Video>, ui: MetaDetailsUiState) {
            val ctx = rowView.context
            val tokens = themeController.tokens.value
            headerView.text = ctx.getString(R.string.episodes_episode)
            headerView.setTextColor(tokens.textPrimary)
            headerView.applyTvFont(tokens, bold = true)
            val cardW = ctx.dp(260)
            val cardH = ctx.dp(146)
            rowView.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardH + ctx.dp(72))
            val adapter = DpadCardAdapterFactory.create(
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                cornerRadiusPx = ctx.dpF(12f),
                showLabels = true,
                tokensProvider = { themeController.tokens.value },
                onItemClick = { card ->
                    (card.payload as? Video)?.let { ep -> launchPlay(meta, episode = ep) }
                },
                onItemLongClick = { card ->
                    (card.payload as? Video)?.let { ep -> showEpisodeOptions(meta, ep) }
                }
            )
            rowView.adapter = adapter
            val cards = episodes.map { ep ->
                val s = ep.season
                val e = ep.episode
                val pair = if (s != null && e != null) s to e else null
                val progress = pair?.let { ui.episodeProgressMap[it] }
                val watched = pair != null && ui.watchedEpisodes.contains(pair)
                LeanbackCardItem.Episode(
                    key = ep.id,
                    title = ep.title,
                    imageUrl = ep.thumbnail ?: meta.backdropUrl,
                    description = ep.overview,
                    episodeNumber = e,
                    seasonNumber = s,
                    episodeLabel = if (s != null && e != null) "S$s E$e" else null,
                    runtimeMinutes = ep.runtime,
                    progressPercent = progress?.progressPercentage?.times(100f)?.toInt()?.coerceIn(1, 100),
                    isWatched = watched,
                    isRewatched = pair != null && ui.rewatchEpisodes.contains(pair),
                    releaseDate = ep.released,
                    imdbRating = pair?.let { ui.episodeImdbRatings[it] }?.let { "%.1f".format(it) },
                    blurThumbnail = ui.blurUnwatchedEpisodes && !watched,
                    payload = ep
                )
            }
            adapter.submitItems(cards)
        }

        fun bindCast(members: List<MetaCastMember>) {
            val ctx = rowView.context
            val tokens = themeController.tokens.value
            headerView.text = ctx.getString(R.string.detail_tab_cast)
            headerView.setTextColor(tokens.textPrimary)
            headerView.applyTvFont(tokens, bold = true)
            val cardW = ctx.dp(116)
            val cardH = ctx.dp(116)
            rowView.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardH + ctx.dp(64))
            val adapter = DpadCardAdapterFactory.create(
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                cornerRadiusPx = cardW / 2f,
                showLabels = true,
                tokensProvider = { themeController.tokens.value },
                onItemClick = { card ->
                    val member = card.payload as? MetaCastMember ?: return@create
                    val tmdbId = member.tmdbId ?: return@create
                    pushChildDetail(NavDestination.CastDetail(personId = tmdbId, personName = member.name))
                }
            )
            rowView.adapter = adapter
            adapter.submitItems(
                members.mapIndexed { idx, m ->
                    LeanbackCardItem.Avatar(
                        key = "cast_${m.tmdbId ?: idx}_${m.name}",
                        title = m.name,
                        imageUrl = m.photo,
                        subtitle = m.character,
                        payload = m
                    )
                }
            )
        }

        fun bindPosters(rowKey: String, title: String, items: List<MetaPreview>) {
            val ctx = rowView.context
            val tokens = themeController.tokens.value
            headerView.text = title
            headerView.setTextColor(tokens.textPrimary)
            headerView.applyTvFont(tokens, bold = true)
            val cardW = ctx.dp(126)
            val cardH = ctx.dp(189)
            rowView.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardH + ctx.dp(64))
            val adapter = DpadCardAdapterFactory.create(
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                cornerRadiusPx = ctx.dpF(12f),
                showLabels = true,
                tokensProvider = { themeController.tokens.value },
                onItemClick = { card ->
                    val preview = card.payload as? MetaPreview ?: return@create
                    pushChildDetail(NavDestination.Detail(preview.id, preview.apiType))
                }
            )
            rowView.adapter = adapter
            adapter.submitItems(
                items.map { p ->
                    LeanbackCardItem.Poster(
                        key = "${rowKey}_${p.id}",
                        title = p.name,
                        imageUrl = p.poster,
                        fallbackImageUrl = p.background,
                        badgeText = p.imdbRating?.let { "★ %.1f".format(it) },
                        payload = p
                    )
                }
            )
        }
    }

    companion object {
        private const val MAX_NESTED_DETAIL_DEPTH = 8
    }
}
