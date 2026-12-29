package com.example.solar_alarm.createAlarm

import android.Manifest
import android.database.sqlite.SQLiteConstraintException
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.AdapterView.OnItemSelectedListener
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import com.example.solar_alarm.R
import com.example.solar_alarm.activities.NavActivity
import com.example.solar_alarm.alarmList.SolarAlarmListFragment
import com.example.solar_alarm.data.enums.OffsetTypeEnum
import com.example.solar_alarm.data.enums.SolarTimeTypeEnum
import com.example.solar_alarm.data.tables.Location
import com.example.solar_alarm.data.tables.SolarAlarm
import com.example.solar_alarm.data.tables.SolarTime
import com.example.solar_alarm.data.viewmodels.LocationListViewModel
import com.example.solar_alarm.data.viewmodels.SolarAlarmViewModel
import com.example.solar_alarm.data.viewmodels.SolarTimeViewModel
import com.example.solar_alarm.databinding.FragmentCreatealarmBinding
import com.example.solar_alarm.util.PermissionUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RequiresApi(Build.VERSION_CODES.O)
@AndroidEntryPoint
class CreateAlarmFragment : Fragment()
{
    private var _binding: FragmentCreatealarmBinding? = null
    private val binding get() = _binding!!

    private val locationListViewModel: LocationListViewModel by activityViewModels()
    private val solarTimeViewModel: SolarTimeViewModel by activityViewModels()
    private val solarAlarmViewModel: SolarAlarmViewModel by activityViewModels()
    private var dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE dd-MMM-uuuu\nhh:mm a")
    private var solarTimes: List<SolarTime> = emptyList()

    private var pendingScheduleAction: (() -> Unit)? = null

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (!isGranted) {
                Toast.makeText(
                    context,
                    "Notification permission not granted. Alarms will ring, but heads-up alerts will not appear.",
                    Toast.LENGTH_LONG
                ).show()
            }
            pendingScheduleAction?.invoke()
            pendingScheduleAction = null
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCreatealarmBinding.inflate(inflater, container, false)
        
        locationListViewModel.allLocations.observe(viewLifecycleOwner, Observer
        {
            locations ->
            val namesList = locations.map { it.Name }
            binding.fragmentCreatealarmLocationSpinner.adapter = ArrayAdapter(requireActivity().baseContext, android.R.layout.simple_spinner_item, namesList )
        })

        binding.fragmentCreatealarmAlarmtimeSpinner.adapter = ArrayAdapter(requireActivity().baseContext, android.R.layout.simple_spinner_item, OffsetTypeEnum.values())
        binding.fragmentCreatealarmSettimeSpinner.adapter   = ArrayAdapter(requireActivity().baseContext, android.R.layout.simple_spinner_item, SolarTimeTypeEnum.values())

        setPickers()
        binding.fragmentCreatealarmLocationSpinner.onItemSelectedListener = object : OnItemSelectedListener
        {
            @RequiresApi(api = Build.VERSION_CODES.O)
            override fun onItemSelected(adapterView: AdapterView<*>, view: View, locationPosition: Int, l: Long)
            {
                val newSelectedLocation = locationListViewModel.allLocations.value?.getOrNull(locationPosition)
                
                lifecycleScope.launch {
                    if (newSelectedLocation != null)
                    {
                        val result = solarTimeViewModel.getWeeklySolarTimes(newSelectedLocation)
                        result.onSuccess { times ->
                            solarTimes = ArrayList(times)

                            if (solarTimes.isNotEmpty() && _binding != null)
                            {
                                binding.fragmentCreatealarmSunriseData.text   = solarTimes[0].getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.Sunrise)?.format(dateTimeFormatter) ?: "N/A"
                                binding.fragmentCreatealarmSolarnoonData.text = solarTimes[0].getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.SolarNoon)?.format(dateTimeFormatter) ?: "N/A"
                                binding.fragmentCreatealarmSunsetData.text    = solarTimes[0].getLocalZonedDateTimeOrNull(SolarTimeTypeEnum.Sunset)?.format(dateTimeFormatter) ?: "N/A"
                            }
                        }.onFailure { error ->
                            if (isAdded)
                            {
                                Toast.makeText(requireContext(), "Failed to get solar times: ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }

            override fun onNothingSelected(adapterView: AdapterView<*>?) {}
        }

        binding.fragmentCreatealarmRecurring.setOnCheckedChangeListener { buttonView, isChecked ->
            if (isChecked)
            {
                binding.fragmentCreatealarmRecurringOptions.visibility = View.VISIBLE
            }
            else
            {

                binding.fragmentCreatealarmRecurringOptions.visibility = View.GONE
            }
        }

        binding.fragmentCreatealarmAlarmtimeSpinner.onItemSelectedListener = object : OnItemSelectedListener {
            override fun onItemSelected(adapterView: AdapterView<*>, view: View, position: Int, l: Long) {
                if (adapterView.getItemAtPosition(position).toString() == "Before" || adapterView.getItemAtPosition(position).toString() == "After") {
                    binding.fragmentCreatealarmSetHours.visibility = View.VISIBLE
                    binding.fragmentCreatealarmSetMins.visibility = View.VISIBLE
                } else {
                    binding.fragmentCreatealarmSetHours.visibility = View.GONE
                    binding.fragmentCreatealarmSetMins.visibility = View.GONE
                }
            }

            override fun onNothingSelected(adapterView: AdapterView<*>?) {}
        }

        if (DebugSettings.isDebug) {
            binding.fragmentCreatealarmDebugOneMinute.visibility = View.VISIBLE
            binding.fragmentCreatealarmDebugOneMinute.isChecked = DebugSettings.ringOneMinuteAfterCreation
            binding.fragmentCreatealarmDebugOneMinute.setOnCheckedChangeListener { _, isChecked ->
                DebugSettings.ringOneMinuteAfterCreation = isChecked
            }
        } else {
            binding.fragmentCreatealarmDebugOneMinute.visibility = View.GONE
        }

        binding.fragmentCreatealarmScheduleAlarm.setOnClickListener { v ->
            val offsetTypeEnum    = binding.fragmentCreatealarmAlarmtimeSpinner.selectedItem as OffsetTypeEnum
            val solarTimeTypeItem = binding.fragmentCreatealarmSettimeSpinner.selectedItem   as SolarTimeTypeEnum

            if (solarTimes.isEmpty()) {
                Toast.makeText(requireContext(), "Please select a location with available solar times.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (resolveValidatedTitle() == null) {
                return@setOnClickListener
            }

            checkPermissionsAndSchedule(solarTimes[0], offsetTypeEnum, solarTimeTypeItem)
        }

        return binding.root
    }

    private fun checkPermissionsAndSchedule(
        initialSolarTimeItem: SolarTime,
        alarmTypeId: OffsetTypeEnum,
        solarTimeTypeId: SolarTimeTypeEnum
    ) {
        val currentContext = context ?: return

        // 1. Exact Alarm permission check on Android 12+ (API 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PermissionUtils.hasExactAlarmPermission(currentContext)) {
            PermissionUtils.showExactAlarmDialog(requireContext()) {
                checkNotificationAndSchedule(initialSolarTimeItem, alarmTypeId, solarTimeTypeId)
            }
            return
        }

        checkNotificationAndSchedule(initialSolarTimeItem, alarmTypeId, solarTimeTypeId)
    }

    private fun checkNotificationAndSchedule(
        initialSolarTimeItem: SolarTime,
        alarmTypeId: OffsetTypeEnum,
        solarTimeTypeId: SolarTimeTypeEnum
    ) {
        val currentContext = context ?: return

        // 2. Notification permission check on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !PermissionUtils.hasNotificationPermission(currentContext)) {
            pendingScheduleAction = {
                scheduleAlarm(initialSolarTimeItem, alarmTypeId, solarTimeTypeId)
            }
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        scheduleAlarm(initialSolarTimeItem, alarmTypeId, solarTimeTypeId)
    }

    private fun resolveValidatedTitle(): String? {
        val titleText = binding.fragmentCreatealarmTitle.text.toString().trim()
        val alarmTitle = if (titleText.isEmpty() && DebugSettings.ringOneMinuteAfterCreation) {
            "[DEBUG] 1-Min Alarm"
        } else {
            titleText
        }

        if (alarmTitle.isBlank()) {
            val errorMessage = getString(R.string.error_alarm_title_empty)
            binding.fragmentCreatealarmTitle.error = errorMessage
            binding.fragmentCreatealarmTitle.requestFocus()
            if (isAdded) {
                Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_SHORT).show()
            }
            return null
        }

        binding.fragmentCreatealarmTitle.error = null
        return alarmTitle
    }

    private fun scheduleAlarm(initialSolarTimeItem: SolarTime, alarmTypeId: OffsetTypeEnum, solarTimeTypeId: SolarTimeTypeEnum)
    {
        val alarmTitle = resolveValidatedTitle() ?: return
        val isRecurring = binding.fragmentCreatealarmRecurring.isChecked
        val mon = binding.fragmentCreatealarmCheckMon.isChecked
        val tue = binding.fragmentCreatealarmCheckTue.isChecked
        val wed = binding.fragmentCreatealarmCheckWed.isChecked
        val thu = binding.fragmentCreatealarmCheckThu.isChecked
        val fri = binding.fragmentCreatealarmCheckFri.isChecked
        val sat = binding.fragmentCreatealarmCheckSat.isChecked
        val sun = binding.fragmentCreatealarmCheckSun.isChecked
        val offsetHours = binding.fragmentCreatealarmSetHours.value
        val offsetMinutes = binding.fragmentCreatealarmSetMins.value
        val selectedLocation = locationListViewModel.allLocations.value?.getOrNull(
            binding.fragmentCreatealarmLocationSpinner.selectedItemPosition
        )

        lifecycleScope.launch {
            try
            {
                val solarAlarmItem = try {
                    SolarAlarm(true,
                               alarmTitle,
                               initialSolarTimeItem.LocationId,
                               initialSolarTimeItem.Id,
                               isRecurring,
                               mon,
                               tue,
                               wed,
                               thu,
                               fri,
                               sat,
                               sun,
                               alarmTypeId,
                               solarTimeTypeId,
                               offsetHours,
                               offsetMinutes)
                } catch (_: IllegalArgumentException) {
                    if (isAdded) {
                        val errorMessage = getString(R.string.error_alarm_title_empty)
                        _binding?.fragmentCreatealarmTitle?.apply {
                            error = errorMessage
                            requestFocus()
                        }
                        Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val targetSolarTime = AlarmScheduler.resolveTargetSolarTime(
                    solarAlarmItem,
                    solarTimes,
                    fetchSolarTime = { date ->
                        selectedLocation?.let { loc ->
                            solarTimeViewModel.getSolarTime(loc, date).getOrNull()
                        }
                    }
                )
                solarAlarmItem.SolarTimeId = targetSolarTime.Id

                if (!DebugSettings.ringOneMinuteAfterCreation &&
                    targetSolarTime.getLocalZonedDateTimeOrNull(solarAlarmItem.SolarTimeTypeId) == null
                ) {
                    if (isAdded) {
                        Toast.makeText(
                            requireContext(),
                            "${solarAlarmItem.SolarTimeTypeId.Name} does not occur on ${targetSolarTime.SolarDate} at this location.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return@launch
                }

                val insertedId = solarAlarmViewModel.insert(solarAlarmItem)
                solarAlarmItem.Id = insertedId.toInt()
                
                val currentContext = context
                if (currentContext != null) {
                    AlarmScheduler(solarAlarmItem,
                        targetSolarTime,
                        solarAlarmItem.OffsetHours,
                        solarAlarmItem.OffsetMinutes).schedule(currentContext)
                    
                    (activity as? NavActivity)?.replaceFragment(SolarAlarmListFragment())
                }
            }
            catch (sqLiteConstraintException: SQLiteConstraintException)
            {
                if (isAdded) {
                    Toast.makeText(requireContext(), "Alarm already exists", Toast.LENGTH_LONG).show()
                }
            }
            catch (exception: Exception)
            {
                if (exception is kotlinx.coroutines.CancellationException) throw exception
                exception.printStackTrace()
                if (isAdded) {
                    Toast.makeText(requireContext(), "Unable to create alarm.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    fun setPickers() {
        binding.fragmentCreatealarmSetHours.minValue = 0
        binding.fragmentCreatealarmSetHours.maxValue = 23
        binding.fragmentCreatealarmSetMins.minValue = 0
        binding.fragmentCreatealarmSetMins.maxValue = 59
    }
}
