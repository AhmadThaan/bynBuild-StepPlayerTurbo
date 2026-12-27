package com.stepplayer.turbo

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.stepplayer.turbo.databinding.PageBattleBinding
import com.stepplayer.turbo.databinding.PageGamesBinding
import com.stepplayer.turbo.databinding.PageNetworkBinding

/** صفحة تعمل مؤقتاتها فقط وهي ظاهرة، وتعرض بطاقاتها بالتتابع. */
abstract class PageFragment : Fragment() {
    protected val screen get() = requireActivity() as MainActivity

    protected abstract fun content(): ViewGroup?
    protected abstract fun resumePage()
    protected abstract fun pausePage()

    override fun onStart() {
        super.onStart()
        if (!isHidden) show()
    }

    override fun onStop() {
        pausePage()
        super.onStop()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden) pausePage() else show()
    }

    private fun show() {
        content()?.let { staggerIn(it) }
        resumePage()
    }
}

class BattleFragment : PageFragment() {
    private var binding: PageBattleBinding? = null
    private var battle: BattleController? = null
    private var tools: ToolsController? = null
    private var dash: DashboardController? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val view = PageBattleBinding.inflate(inflater, container, false)
        binding = view
        return view.root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        val ui = binding ?: return
        battle = BattleController(screen, ui, { screen.turbo(it) }, { screen.pulse() })
        tools = ToolsController(screen, ui.tools, ui.postCard.postReport)
        dash = DashboardController(screen, ui.dash)
        refreshApps()
    }

    fun refreshApps() {
        battle?.showGames(screen.apps)
    }

    override fun content() = binding?.content

    override fun resumePage() {
        battle?.start()
        tools?.start()
        dash?.start()
    }

    override fun pausePage() {
        battle?.stop()
        tools?.stop()
        dash?.stop()
    }

    override fun onDestroyView() {
        battle?.release()
        tools?.stop()
        battle = null
        tools = null
        dash?.release()
        dash = null
        binding = null
        super.onDestroyView()
    }
}

class GamesFragment : PageFragment() {
    private var binding: PageGamesBinding? = null
    private var games: GamesController? = null
    private var tools: ToolsController? = null
    private var dash: DashboardController? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val view = PageGamesBinding.inflate(inflater, container, false)
        binding = view
        return view.root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        val ui = binding ?: return
        games = GamesController(screen, ui, { Ads.withReward(screen) { screen.turbo(null) } }, { screen.turbo(it) }, { screen.loadApps() })
        tools = ToolsController(screen, ui.tools, ui.postCard.postReport)
        dash = DashboardController(screen, ui.dash)
        refreshApps()
    }

    fun refreshApps() {
        games?.showApps(screen.apps)
    }

    fun showResult(text: String) {
        binding?.result?.text = text
    }

    override fun content() = binding?.content

    override fun resumePage() {
        tools?.start()
        dash?.start()
    }

    override fun pausePage() {
        tools?.stop()
        dash?.stop()
    }

    override fun onDestroyView() {
        tools?.stop()
        games = null
        tools = null
        dash?.release()
        dash = null
        binding = null
        super.onDestroyView()
    }
}

class NetworkFragment : PageFragment() {
    private var binding: PageNetworkBinding? = null
    private var network: NetworkController? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val view = PageNetworkBinding.inflate(inflater, container, false)
        binding = view
        return view.root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        val ui = binding ?: return
        network = NetworkController(screen, ui) { screen.pulse() }
    }

    override fun content() = binding?.content

    override fun resumePage() = Unit

    override fun pausePage() {
        network?.stopPing()
    }

    override fun onDestroyView() {
        network?.release()
        network = null
        binding = null
        super.onDestroyView()
    }
}
