package com.example.guitartuner.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.guitartuner.R
import com.example.guitartuner.music.TuningRepository
import com.example.guitartuner.ui.tuner.TuningLibraryFragment

/**
 * First launch: "How do you want to tune?" — a grid with "All sounds" (chromatic tuner) and
 * every instrument from tunings.json. Picking one selects its first tuning and opens the
 * tuner; "Skip for now" opens the tuner with the default. Shown once (can be changed later
 * in the tuning library).
 */
class OnboardingFragment : Fragment(R.layout.fragment_onboarding) {

    private val main get() = requireActivity() as MainActivity

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val repository = TuningRepository.get(requireContext())
        val instruments = repository.tunings.map { it.instrument }.distinct()

        val grid = view.findViewById<RecyclerView>(R.id.grid)
        grid.layoutManager = GridLayoutManager(requireContext(), 2)
        grid.adapter = Adapter(listOf(ALL_SOUNDS) + instruments)
        view.findViewById<View>(R.id.skip_button).setOnClickListener { main.finishOnboarding(R.id.nav_tuner) }
    }

    private fun pick(instrument: String) {
        if (instrument == ALL_SOUNDS) {
            main.finishOnboarding(R.id.nav_chromatic)
            return
        }
        val repository = TuningRepository.get(requireContext())
        repository.tunings.firstOrNull { it.instrument == instrument }?.let { main.settings.tuningId = it.id }
        main.finishOnboarding(R.id.nav_tuner)
    }

    private fun label(instrument: String): String = when (instrument) {
        ALL_SOUNDS -> getString(R.string.all_sounds)
        "Guitar" -> getString(R.string.inst_guitar)
        "Bass Guitar" -> getString(R.string.inst_bass_guitar)
        "Ukulele" -> getString(R.string.inst_ukulele)
        "Violin" -> getString(R.string.inst_violin)
        "Viola" -> getString(R.string.inst_viola)
        "Cello" -> getString(R.string.inst_cello)
        "Doublebass" -> getString(R.string.inst_doublebass)
        "Flute" -> getString(R.string.inst_flute)
        "Trumpet" -> getString(R.string.inst_trumpet)
        else -> instrument
    }

    private inner class Adapter(private val items: List<String>) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(
                LayoutInflater.from(parent.context).inflate(R.layout.item_onboarding_card, parent, false),
            ) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val item = items[position]
            val v = holder.itemView
            v.findViewById<ImageView>(R.id.card_icon).setImageResource(
                if (item == ALL_SOUNDS) R.drawable.ic_all_sounds else TuningLibraryFragment.iconFor(item),
            )
            v.findViewById<TextView>(R.id.card_label).text = label(item)
            v.setOnClickListener { pick(item) }
        }
    }

    private companion object {
        const val ALL_SOUNDS = "__all__"
    }
}
