package com.example.solar_alarm.alarmList

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.solar_alarm.createAlarm.AlarmScheduler
import com.example.solar_alarm.createAlarm.CreateAlarmFragment
import com.example.solar_alarm.createAlarm.UpdateAlarmFragment
import com.example.solar_alarm.data.tables.SolarAlarmWithDetails
import com.example.solar_alarm.data.viewmodels.LocationListViewModel
import com.example.solar_alarm.data.viewmodels.SolarAlarmViewModel
import com.example.solar_alarm.data.viewmodels.SolarTimeViewModel
import com.example.solar_alarm.location.LocationCreateFragment
import com.example.solar_alarm.R
import com.example.solar_alarm.databinding.FragmentListalarmsBinding
import com.example.solar_alarm.util.PermissionUtils
import com.example.solar_alarm.util.ThemePreferences
import androidx.appcompat.app.AppCompatDelegate
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.LocalDate

@RequiresApi(Build.VERSION_CODES.O)
@AndroidEntryPoint
class SolarAlarmListFragment : Fragment(), OnToggleAlarmListener
{
    private var _binding: FragmentListalarmsBinding? = null
    private val binding get() = _binding!!

    private val locationListViewModel: LocationListViewModel by activityViewModels()
    private val solarTimeViewModel: SolarTimeViewModel by activityViewModels()
    private val solarAlarmViewModel: SolarAlarmViewModel by activityViewModels()

    @RequiresApi(api = Build.VERSION_CODES.O)
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View
    {
        _binding = FragmentListalarmsBinding.inflate(inflater, container, false)
        val solarAlarmListAdapter = SolarAlarmListAdapter(
            emptyList(),
            onToggleListener = this,
            onItemClick = { solarAlarmWithDetails ->
                val updateAlarmFragment = UpdateAlarmFragment.newInstance(solarAlarmWithDetails.solarAlarm)
                replaceFragment(updateAlarmFragment)
            },
            onItemLongClick = { solarAlarmWithDetails ->
                showDeleteDialog(solarAlarmWithDetails)
            },
            onEditClick = { solarAlarmWithDetails ->
                val updateAlarmFragment = UpdateAlarmFragment.newInstance(solarAlarmWithDetails.solarAlarm)
                replaceFragment(updateAlarmFragment)
            },
            onDeleteClick = { solarAlarmWithDetails ->
                showDeleteDialog(solarAlarmWithDetails)
            }
        )
        val recyclerView = binding.fragmentListalarmsRecylerView

        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = solarAlarmListAdapter

        solarAlarmViewModel.allSolarAlarmsWithDetails.observe(viewLifecycleOwner) { solarAlarms ->
            solarAlarmListAdapter.UpdateSolarAlarms(solarAlarms)
        }

        binding.themeToggleButton.setOnClickListener { showThemeMenu(it) }
        binding.addButton.setOnClickListener { showPopupMenu(it) }

        return binding.root
    }

    override fun onToggle(solarAlarmWithDetails: SolarAlarmWithDetails, isChecked: Boolean) {
        val solarAlarm = solarAlarmWithDetails.solarAlarm
        val solarTime = solarAlarmWithDetails.solarTime
        val location = solarAlarmWithDetails.location
        val currentContext = context ?: return

        if (isChecked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PermissionUtils.hasExactAlarmPermission(currentContext)) {
                PermissionUtils.showExactAlarmDialog(requireContext())
            }

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val todaySolarTime = solarTimeViewModel.getSolarTime(location, LocalDate.now()).getOrNull()
                    val candidateSolarTimes = listOfNotNull(todaySolarTime).ifEmpty { listOf(solarTime) }
                    val targetSolarTime = AlarmScheduler.resolveTargetSolarTime(
                        solarAlarm,
                        candidateSolarTimes,
                        fetchSolarTime = { date ->
                            solarTimeViewModel.getSolarTime(location, date).getOrNull()
                        }
                    )
                    if (!com.example.solar_alarm.createAlarm.DebugSettings.ringOneMinuteAfterCreation &&
                        targetSolarTime.getLocalZonedDateTimeOrNull(solarAlarm.SolarTimeTypeId) == null
                    ) {
                        solarAlarm.Active = false
                        _binding?.fragmentListalarmsRecylerView?.adapter?.notifyDataSetChanged()
                        if (isAdded) {
                            Toast.makeText(
                                requireContext(),
                                "${solarAlarm.SolarTimeTypeId.Name} does not occur on ${targetSolarTime.SolarDate} at this location.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        return@launch
                    }

                    solarAlarm.Active = true
                    solarAlarm.SolarTimeId = targetSolarTime.Id
                    solarAlarmViewModel.update(solarAlarm)

                    AlarmScheduler(
                        solarAlarm,
                        targetSolarTime,
                        solarAlarm.OffsetHours,
                        solarAlarm.OffsetMinutes
                    ).schedule(currentContext)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    e.printStackTrace()
                    if (isAdded) {
                        Toast.makeText(requireContext(), "Failed to enable alarm", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else {
            solarAlarm.Active = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    AlarmScheduler(
                        solarAlarm,
                        solarTime,
                        solarAlarm.OffsetHours,
                        solarAlarm.OffsetMinutes
                    ).cancel(currentContext)
                    AlarmScheduler.cancelSnooze(currentContext, solarAlarm.Id)

                    solarAlarmViewModel.update(solarAlarm)
                    if (isAdded) {
                        Toast.makeText(requireContext(), "${solarAlarm.Name} turned off", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    e.printStackTrace()
                    if (isAdded) {
                        Toast.makeText(requireContext(), "Failed to disable alarm", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun showPopupMenu(view: View) {
        val popup = PopupMenu(requireContext(), view)
        val inflater: MenuInflater = popup.menuInflater
        inflater.inflate(R.menu.fab_menu, popup.menu)

        popup.setOnMenuItemClickListener { item: MenuItem ->
            when (item.itemId) {
                R.id.action_option_create_location -> {
                    replaceFragment(LocationCreateFragment())
                    true
                }
                R.id.action_option_create_alarm -> {
                    replaceFragment(CreateAlarmFragment())
                    true
                }
                else -> false
            }
        }

        popup.show()
    }

    private fun showThemeMenu(view: View) {
        val popup = PopupMenu(requireContext(), view)
        popup.menuInflater.inflate(R.menu.theme_menu, popup.menu)

        val currentMode = ThemePreferences.getSavedNightMode(requireContext())
        when (currentMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> popup.menu.findItem(R.id.action_theme_light).isChecked = true
            AppCompatDelegate.MODE_NIGHT_YES -> popup.menu.findItem(R.id.action_theme_dark).isChecked = true
            else -> popup.menu.findItem(R.id.action_theme_system).isChecked = true
        }

        popup.setOnMenuItemClickListener { item ->
            val mode = when (item.itemId) {
                R.id.action_theme_light -> AppCompatDelegate.MODE_NIGHT_NO
                R.id.action_theme_dark -> AppCompatDelegate.MODE_NIGHT_YES
                R.id.action_theme_system -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> return@setOnMenuItemClickListener false
            }
            ThemePreferences.setNightMode(requireContext(), mode)
            true
        }

        popup.show()
    }

    private fun showDeleteDialog(solarAlarmWithDetails: SolarAlarmWithDetails) {
        val solarAlarm = solarAlarmWithDetails.solarAlarm
        val solarTime = solarAlarmWithDetails.solarTime
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete Alarm")
            .setMessage("Are you sure you want to delete '${solarAlarm.Name}'?")
            .setPositiveButton("Delete") { _, _ ->
                val currentContext = context
                if (currentContext != null) {
                    AlarmScheduler(
                        solarAlarm,
                        solarTime,
                        solarAlarm.OffsetHours,
                        solarAlarm.OffsetMinutes
                    ).cancel(currentContext)
                }
                solarAlarmViewModel.delete(solarAlarm)
                Toast.makeText(requireContext(), "Alarm deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun replaceFragment(fragment: Fragment)
    {
        val navActivity = activity as? com.example.solar_alarm.activities.NavActivity
        if (navActivity != null)
        {
            navActivity.replaceFragment(fragment)
        }
        else
        {
            parentFragmentManager.beginTransaction()
                .replace(R.id.frame_layout, fragment)
                .addToBackStack(null)
                .commit()
        }
    }
}
