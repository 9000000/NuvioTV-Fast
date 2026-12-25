package com.nuvio.tv.ui.dpad.screens.calendar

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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.CalendarViewMode
import com.nuvio.tv.ui.dpad.adapter.DpadCardAdapterFactory
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.icons.TvIcons
import com.nuvio.tv.ui.dpad.navigation.NavDestination
import com.nuvio.tv.ui.dpad.navigation.requireAppNavigator
import com.nuvio.tv.ui.dpad.theme.NativeThemeController
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvActionButtonView
import com.nuvio.tv.ui.dpad.widgets.TvEmptyStateView
import com.nuvio.tv.ui.dpad.widgets.TvFilterChipView
import com.nuvio.tv.ui.dpad.widgets.TvLoadingIndicatorView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem
import com.nuvio.tv.ui.screens.calendar.CalendarDay
import com.nuvio.tv.ui.screens.calendar.CalendarMonthCell
import com.nuvio.tv.ui.screens.calendar.CalendarUiState
import com.nuvio.tv.ui.screens.calendar.CalendarViewModel
import com.nuvio.tv.ui.screens.calendar.buildMonthGrid
import com.nuvio.tv.ui.screens.calendar.calendarKey
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.NextUpInfo
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/**
 * Pure Android View + [DpadRecyclerView] Calendar screen (Month 7-col grid + Day Panel, or Agenda list).
 * Replaces Compose `CalendarScreen`, `CalendarMonthView`, `CalendarAgendaView`, `CalendarDayPanel`.
 */
@AndroidEntryPoint
class DpadCalendarFragment : Fragment() {

    @Inject lateinit var themeController: NativeThemeController

    private val viewModel: CalendarViewModel by viewModels()

    private var rootLayout: LinearLayout? = null
    private var titleView: TextView? = null
    private var updatingView: TextView? = null
    private var monthModeChip: TvFilterChipView? = null
    private var agendaModeChip: TvFilterChipView? = null

    private var monthContainer: LinearLayout? = null
    private var prevMonthBtn: TvActionButtonView? = null
    private var nextMonthBtn: TvActionButtonView? = null
    private var monthLabelView: TextView? = null
    private var monthGrid: DpadGridRecyclerView? = null
    private var dayPanelHeader: TextView? = null
    private var dayPanelList: DpadVerticalRecyclerView? = null

    private var agendaList: DpadVerticalRecyclerView? = null
    private var loadingView: TvLoadingIndicatorView? = null
    private var emptyView: TvEmptyStateView? = null

    private var displayedMonth: YearMonth = YearMonth.now()
    private var selectedDate: LocalDate = LocalDate.now()
    private var latestState: CalendarUiState = CalendarUiState()

    private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    private val dateHeaderFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val tokens = themeController.tokens.value

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(tokens.background)
            setPaddingRelative(ctx.dp(44), ctx.dp(28), ctx.dp(44), ctx.dp(20))
        }
        rootLayout = root

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(ctx).apply {
            text = ctx.getString(R.string.calendar_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        }
        titleView = title
        header.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val updating = TextView(ctx).apply {
            text = ctx.getString(R.string.calendar_updating)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            visibility = View.GONE
        }
        updatingView = updating
        header.addView(updating, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = ctx.dp(14)
        })

        val monthChip = TvFilterChipView(ctx).apply {
            setLabel(ctx.getString(R.string.calendar_view_month))
            setOnClickListener { viewModel.setViewMode(CalendarViewMode.MONTH) }
        }
        monthModeChip = monthChip
        header.addView(monthChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = ctx.dp(10)
        })

        val agendaChip = TvFilterChipView(ctx).apply {
            setLabel(ctx.getString(R.string.calendar_view_agenda))
            setOnClickListener { viewModel.setViewMode(CalendarViewMode.AGENDA) }
        }
        agendaModeChip = agendaChip
        header.addView(agendaChip)

        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(18)
        })

        val bodyFrame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val monthSplit = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        monthContainer = monthSplit

        val leftMonth = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(0, 0, ctx.dp(24), 0)
        }
        val monthNav = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val prevBtn = TvActionButtonView(ctx).apply {
            setIcon(TvIcons.Back)
            setLabel(ctx.getString(R.string.calendar_previous_month))
            setOnClickListener { shiftMonth(-1) }
        }
        prevMonthBtn = prevBtn
        monthNav.addView(prevBtn)

        val monthLbl = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
        }
        monthLabelView = monthLbl
        monthNav.addView(monthLbl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val nextBtn = TvActionButtonView(ctx).apply {
            setIcon(TvIcons.ChevronRight)
            setLabel(ctx.getString(R.string.calendar_next_month))
            setOnClickListener { shiftMonth(+1) }
        }
        nextMonthBtn = nextBtn
        monthNav.addView(nextBtn)

        leftMonth.addView(monthNav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(10)
        })

        val dowRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        DayOfWeek.values().forEach { dow ->
            val tv = TextView(ctx).apply {
                text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(Locale.getDefault())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(tokens.textSecondary)
                applyTvFont(tokens, bold = true)
                gravity = Gravity.CENTER
            }
            dowRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        leftMonth.addView(dowRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(6)
        })

        val grid = DpadGridRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureGrid(
                spanCount = 7,
                horizontalSpacingPx = ctx.dp(6),
                verticalSpacingPx = ctx.dp(6),
                paddingStartPx = ctx.dp(2),
                paddingTopPx = ctx.dp(4),
                paddingEndPx = ctx.dp(2),
                paddingBottomPx = ctx.dp(4)
            )
            onNavigateStartEdge = { requireAppNavigator().openSidebar() }
        }
        monthGrid = grid
        leftMonth.addView(grid)
        monthSplit.addView(leftMonth, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.62f))

        val rightDay = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dpF(14f)
                setColor(tokens.backgroundElevated)
                setStroke(ctx.dp(1), tokens.border)
            }
        }
        val dayHeader = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        }
        dayPanelHeader = dayHeader
        rightDay.addView(dayHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ctx.dp(10)
        })
        val dayList = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(20), itemSpacingPx = ctx.dp(8))
            onNavigateStartEdge = {
                monthGrid?.requestFocus()
                true
            }
        }
        dayPanelList = dayList
        rightDay.addView(dayList)
        monthSplit.addView(rightDay, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.38f))

        bodyFrame.addView(monthSplit, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val agenda = DpadVerticalRecyclerView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            configureVerticalLayout(paddingTopPx = ctx.dp(4), paddingBottomPx = ctx.dp(40), itemSpacingPx = ctx.dp(18))
            visibility = View.GONE
        }
        agendaList = agenda
        bodyFrame.addView(agenda)

        val loading = TvLoadingIndicatorView(ctx).apply { visibility = View.GONE }
        loadingView = loading
        bodyFrame.addView(loading, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val empty = TvEmptyStateView(ctx).apply { visibility = View.GONE }
        emptyView = empty
        bodyFrame.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        root.addView(bodyFrame)
        applyTheme(tokens)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    themeController.tokens.collect { applyTheme(it) }
                }
                launch {
                    combine(viewModel.uiState, viewModel.viewMode) { s, m -> s to m }
                        .collect { (state, mode) ->
                            latestState = state
                            render(state, mode ?: CalendarViewMode.MONTH)
                        }
                }
            }
        }
    }

    override fun onDestroyView() {
        monthGrid?.adapter = null
        dayPanelList?.adapter = null
        agendaList?.adapter = null
        rootLayout = null
        titleView = null
        updatingView = null
        monthModeChip = null
        agendaModeChip = null
        monthContainer = null
        prevMonthBtn = null
        nextMonthBtn = null
        monthLabelView = null
        monthGrid = null
        dayPanelHeader = null
        dayPanelList = null
        agendaList = null
        loadingView = null
        emptyView = null
        super.onDestroyView()
    }

    private fun applyTheme(tokens: NuvioNativeThemeTokens) {
        rootLayout?.setBackgroundColor(tokens.background)
        titleView?.setTextColor(tokens.textPrimary)
        titleView?.applyTvFont(tokens, bold = true)
        updatingView?.setTextColor(tokens.primary)
        updatingView?.applyTvFont(tokens, bold = true)
        monthModeChip?.applyTheme(tokens)
        agendaModeChip?.applyTheme(tokens)
        prevMonthBtn?.applyTheme(tokens)
        nextMonthBtn?.applyTheme(tokens)
        monthLabelView?.setTextColor(tokens.textPrimary)
        monthLabelView?.applyTvFont(tokens, bold = true)
        dayPanelHeader?.setTextColor(tokens.textPrimary)
        dayPanelHeader?.applyTvFont(tokens, bold = true)
        loadingView?.applyTheme(tokens)
    }

    private fun shiftMonth(delta: Long) {
        val candidate = displayedMonth.plusMonths(delta)
        val clamped = when {
            candidate.isBefore(latestState.firstMonth) -> latestState.firstMonth
            candidate.isAfter(latestState.lastMonth) -> latestState.lastMonth
            else -> candidate
        }
        if (clamped != displayedMonth) {
            displayedMonth = clamped
            renderMonth(latestState)
        }
    }

    private fun render(state: CalendarUiState, mode: CalendarViewMode) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value

        updatingView?.visibility = if (state.isRefreshing && state.isLoaded) View.VISIBLE else View.GONE
        monthModeChip?.isChipSelected = mode == CalendarViewMode.MONTH
        agendaModeChip?.isChipSelected = mode == CalendarViewMode.AGENDA

        if (!state.isLoaded && state.days.isEmpty()) {
            loadingView?.visibility = View.VISIBLE
            emptyView?.visibility = View.GONE
            monthContainer?.visibility = View.GONE
            agendaList?.visibility = View.GONE
            return
        }
        loadingView?.visibility = View.GONE

        if (state.days.isEmpty() && state.daysByDate.isEmpty()) {
            emptyView?.visibility = View.VISIBLE
            emptyView?.bind(
                title = ctx.getString(R.string.calendar_empty_title),
                subtitle = ctx.getString(R.string.calendar_empty_subtitle),
                tokens = tokens
            )
            monthContainer?.visibility = View.GONE
            agendaList?.visibility = View.GONE
            return
        }
        emptyView?.visibility = View.GONE

        if (mode == CalendarViewMode.MONTH) {
            monthContainer?.visibility = View.VISIBLE
            agendaList?.visibility = View.GONE
            renderMonth(state)
        } else {
            monthContainer?.visibility = View.GONE
            agendaList?.visibility = View.VISIBLE
            renderAgenda(state)
        }
    }

    private fun renderMonth(state: CalendarUiState) {
        val tokens = themeController.tokens.value
        monthLabelView?.text = displayedMonth.format(monthFormatter)
        val cells = buildMonthGrid(displayedMonth, DayOfWeek.MONDAY, state.today, state.daysByDate)
        monthGrid?.adapter = MonthCellAdapter(
            cells = cells,
            selectedDate = selectedDate,
            tokens = tokens,
            onSelect = { cell ->
                selectedDate = cell.date
                renderDayPanel(state)
            }
        )
        renderDayPanel(state)
    }

    private fun renderDayPanel(state: CalendarUiState) {
        val ctx = context ?: return
        val tokens = themeController.tokens.value
        dayPanelHeader?.text = formatDayLabel(selectedDate, state.today)
        val items = state.daysByDate[selectedDate]?.items.orEmpty()
        dayPanelList?.adapter = DayEpisodesAdapter(
            items = items,
            emptyText = ctx.getString(R.string.calendar_day_empty),
            tokens = tokens,
            onEpisodeClick = { openEpisode(it) }
        )
    }

    private fun renderAgenda(state: CalendarUiState) {
        agendaList?.adapter = AgendaAdapter(
            days = state.days,
            state = state,
            tokensProvider = { themeController.tokens.value },
            formatDay = { d -> formatDayLabel(d, state.today) },
            onEpisodeClick = { openEpisode(it) },
            onOpenSidebar = { requireAppNavigator().openSidebar() }
        )
    }

    private fun formatDayLabel(date: LocalDate, today: LocalDate): String {
        val ctx = context ?: return date.toString()
        return when (date) {
            today -> "${ctx.getString(R.string.calendar_today)}  •  ${date.format(dateHeaderFormatter)}"
            today.plusDays(1) -> "${ctx.getString(R.string.calendar_tomorrow)}  •  ${date.format(dateHeaderFormatter)}"
            today.minusDays(1) -> "${ctx.getString(R.string.calendar_yesterday)}  •  ${date.format(dateHeaderFormatter)}"
            else -> date.format(dateHeaderFormatter)
        }
    }

    private fun openEpisode(info: NextUpInfo) {
        requireAppNavigator().navigate(
            NavDestination.Stream(
                videoId = info.videoId,
                contentType = info.contentType,
                title = info.name,
                poster = info.poster,
                backdrop = info.backdrop,
                logo = info.logo,
                season = info.season,
                episode = info.episode,
                episodeName = info.episodeTitle,
                contentId = info.contentId,
                contentName = info.name
            )
        )
    }

    private class MonthCellAdapter(
        private val cells: List<CalendarMonthCell>,
        private val selectedDate: LocalDate,
        private val tokens: NuvioNativeThemeTokens,
        private val onSelect: (CalendarMonthCell) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = cells.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isFocusableInTouchMode = true
                setPadding(ctx.dp(4), ctx.dp(6), ctx.dp(4), ctx.dp(6))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(68))
            }
            val dayTv = TextView(ctx).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                gravity = Gravity.CENTER
            }
            val badgeTv = TextView(ctx).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                gravity = Gravity.CENTER
            }
            box.addView(dayTv)
            box.addView(badgeTv)
            return object : RecyclerView.ViewHolder(box) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val cell = cells[position]
            val box = holder.itemView as LinearLayout
            val dayTv = box.findViewById<TextView>(android.R.id.text1)
            val badgeTv = box.findViewById<TextView>(android.R.id.text2)
            val count = cell.day?.items?.size ?: 0
            val isSelected = cell.date == selectedDate

            dayTv.text = cell.date.dayOfMonth.toString()
            dayTv.setTextColor(
                when {
                    cell.isToday -> tokens.primary
                    cell.inMonth -> tokens.textPrimary
                    else -> tokens.textTertiary
                }
            )
            dayTv.applyTvFont(tokens, bold = cell.isToday || count > 0)

            badgeTv.text = if (count > 0) "• $count" else ""
            badgeTv.setTextColor(tokens.primary)
            badgeTv.applyTvFont(tokens, bold = true)

            fun style(focused: Boolean) {
                box.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = box.dpF(8f)
                    setColor(
                        when {
                            focused -> tokens.focusBackground
                            isSelected -> tokens.backgroundElevated
                            cell.inMonth -> tokens.backgroundCard
                            else -> Color.TRANSPARENT
                        }
                    )
                    if (focused || cell.isToday) {
                        setStroke(
                            if (focused) box.dp(2) else box.dp(1),
                            if (focused) tokens.focusRing else tokens.primary
                        )
                    }
                }
            }
            style(box.hasFocus())
            box.setOnFocusChangeListener { _, focused ->
                style(focused)
                if (focused) onSelect(cell)
            }
            box.setOnClickListener { onSelect(cell) }
        }
    }

    private class DayEpisodesAdapter(
        private val items: List<ContinueWatchingItem.NextUp>,
        private val emptyText: String,
        private val tokens: NuvioNativeThemeTokens,
        private val onEpisodeClick: (NextUpInfo) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = items.size.coerceAtLeast(1)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                setPaddingRelative(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val showTv = TextView(ctx).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val epTv = TextView(ctx).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            row.addView(showTv)
            row.addView(epTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(2)
            })
            return object : RecyclerView.ViewHolder(row) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = holder.itemView as LinearLayout
            val showTv = row.findViewById<TextView>(android.R.id.text1)
            val epTv = row.findViewById<TextView>(android.R.id.text2)
            if (items.isEmpty()) {
                row.isFocusable = false
                showTv.text = emptyText
                showTv.setTextColor(tokens.textSecondary)
                showTv.applyTvFont(tokens)
                epTv.text = ""
                row.background = null
                return
            }
            val info = items[position].info
            row.isFocusable = true
            showTv.text = info.name
            showTv.setTextColor(tokens.textPrimary)
            showTv.applyTvFont(tokens, bold = true)
            epTv.text = buildString {
                append("S${info.season} E${info.episode}")
                info.episodeTitle?.takeIf { it.isNotBlank() }?.let { append("  •  $it") }
            }
            epTv.setTextColor(tokens.textSecondary)
            epTv.applyTvFont(tokens)

            fun style(focused: Boolean) {
                row.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = row.dpF(10f)
                    setColor(if (focused) tokens.focusBackground else tokens.backgroundCard)
                    if (focused) setStroke(row.dp(2), tokens.focusRing)
                }
            }
            style(row.hasFocus())
            row.setOnFocusChangeListener { _, focused -> style(focused) }
            row.setOnClickListener { onEpisodeClick(info) }
        }
    }

    private class AgendaAdapter(
        private val days: List<CalendarDay>,
        private val state: CalendarUiState,
        private val tokensProvider: () -> NuvioNativeThemeTokens,
        private val formatDay: (LocalDate) -> String,
        private val onEpisodeClick: (NextUpInfo) -> Unit,
        private val onOpenSidebar: () -> Boolean
    ) : RecyclerView.Adapter<AgendaAdapter.DayRowVH>() {

        override fun getItemCount(): Int = days.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DayRowVH {
            val ctx = parent.context
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return DayRowVH(root, tokensProvider, onEpisodeClick, onOpenSidebar)
        }

        override fun onBindViewHolder(holder: DayRowVH, position: Int) {
            holder.bind(days[position], state, formatDay)
        }

        class DayRowVH(
            root: LinearLayout,
            private val tokensProvider: () -> NuvioNativeThemeTokens,
            private val onEpisodeClick: (NextUpInfo) -> Unit,
            private val onOpenSidebar: () -> Boolean
        ) : RecyclerView.ViewHolder(root) {

            private val header = TextView(root.context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPaddingRelative(root.dp(4), 0, 0, root.dp(8))
            }
            private val row = DpadRowRecyclerView(root.context).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, root.dp(210))
                configureAlignmentAndSpacing(
                    startPaddingPx = root.dp(4),
                    endPaddingPx = root.dp(24),
                    verticalPaddingPx = root.dp(6),
                    itemSpacingPx = root.dp(14)
                )
                onNavigateStartEdge = { onOpenSidebar() }
            }

            init {
                root.addView(header)
                root.addView(row)
            }

            fun bind(day: CalendarDay, state: CalendarUiState, formatDay: (LocalDate) -> String) {
                val ctx = row.context
                val tokens = tokensProvider()
                header.text = formatDay(day.date)
                header.setTextColor(tokens.textPrimary)
                header.applyTvFont(tokens, bold = true)

                val adapter = DpadCardAdapterFactory.create(
                    cardWidthPx = ctx.dp(248),
                    cardHeightPx = ctx.dp(140),
                    cornerRadiusPx = ctx.dpF(12f),
                    showLabels = true,
                    tokensProvider = tokensProvider,
                    onItemClick = { card ->
                        (card.payload as? NextUpInfo)?.let(onEpisodeClick)
                    }
                )
                row.adapter = adapter
                adapter.submitItems(
                    day.items.map { item ->
                        val info = item.info
                        val watched = state.watchedKeys.contains(item.calendarKey)
                        LeanbackCardItem.Episode(
                            key = item.calendarKey,
                            title = info.name,
                            imageUrl = if (state.useEpisodeThumbnails) info.thumbnail ?: info.backdrop ?: info.poster else info.backdrop ?: info.poster,
                            description = info.episodeTitle,
                            episodeNumber = info.episode,
                            seasonNumber = info.season,
                            episodeLabel = "S${info.season} E${info.episode}",
                            isWatched = watched,
                            blurThumbnail = state.blurUnwatchedEpisodes && !watched,
                            payload = info
                        )
                    }
                )
            }
        }
    }
}
