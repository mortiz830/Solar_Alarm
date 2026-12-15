package com.example.solar_alarm.alarmList

import android.os.Build
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.recyclerview.widget.RecyclerView
import com.example.solar_alarm.data.enums.OffsetTypeEnum
import com.example.solar_alarm.data.tables.SolarAlarmWithDetails
import com.example.solar_alarm.databinding.SolarAlarmListItemBinding
import java.time.DayOfWeek
import java.time.Month

@RequiresApi(Build.VERSION_CODES.O)
class SolarAlarmListAdapter(
    private var solarAlarms: List<SolarAlarmWithDetails>,
    private val onToggleListener: OnToggleAlarmListener? = null,
    private val onItemClick: ((SolarAlarmWithDetails) -> Unit)? = null,
    private val onItemLongClick: ((SolarAlarmWithDetails) -> Unit)? = null,
    private val onEditClick: ((SolarAlarmWithDetails) -> Unit)? = null,
    private val onDeleteClick: ((SolarAlarmWithDetails) -> Unit)? = null
) : RecyclerView.Adapter<SolarAlarmViewHolder>()
{
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SolarAlarmViewHolder
    {
        val binding = SolarAlarmListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return SolarAlarmViewHolder(binding)
    }

    override fun onBindViewHolder(solarAlarmViewHolder: SolarAlarmViewHolder, position: Int)
    {
        val solarAlarmWithDetails = solarAlarms[position]
        val solarAlarm = solarAlarmWithDetails.solarAlarm
        val solarTime = solarAlarmWithDetails.solarTime
        val location = solarAlarmWithDetails.location

        try
        {
            val baseZonedDateTime = solarTime.getLocalZonedDateTimeOrNull(solarAlarm.SolarTimeTypeId)
            solarAlarmViewHolder.binding.alarmName.text = "${solarAlarm.Id} - ${solarAlarm.Name} - ${solarAlarm.OffsetTypeId.Name} ${solarAlarm.SolarTimeTypeId.Name} - ${location.Name}"

            if (baseZonedDateTime != null) {
                var zonedDateTime = baseZonedDateTime
                if (solarAlarm.OffsetTypeId == OffsetTypeEnum.Before) {
                    zonedDateTime = zonedDateTime.minusHours(solarAlarm.OffsetHours.toLong()).minusMinutes(solarAlarm.OffsetMinutes.toLong())
                } else if (solarAlarm.OffsetTypeId == OffsetTypeEnum.After) {
                    zonedDateTime = zonedDateTime.plusHours(solarAlarm.OffsetHours.toLong()).plusMinutes(solarAlarm.OffsetMinutes.toLong())
                }

                val hour12 = when {
                    zonedDateTime.hour == 0 -> 12
                    zonedDateTime.hour > 12 -> zonedDateTime.hour - 12
                    else -> zonedDateTime.hour
                }

                val ampm = if (zonedDateTime.hour >= 12) "PM" else "AM"
                val shorDay = getShortDay(zonedDateTime.dayOfWeek)
                val shortMonth = getShortMonth(zonedDateTime.month)
                val formattedHour = String.format(java.util.Locale.getDefault(), "%02d", hour12)
                val formattedMinute = String.format(java.util.Locale.getDefault(), "%02d", zonedDateTime.minute)

                solarAlarmViewHolder.binding.alarmDateTime.text = "${shorDay} ${zonedDateTime.dayOfMonth}-$shortMonth-${zonedDateTime.year} ${formattedHour}:${formattedMinute} $ampm"
            } else {
                solarAlarmViewHolder.binding.alarmDateTime.text = "${solarTime.SolarDate} - N/A"
            }

            // Configure toggle switch state & visual dimming when inactive
            solarAlarmViewHolder.binding.alarmToggleSwitch.setOnCheckedChangeListener(null)
            solarAlarmViewHolder.binding.alarmToggleSwitch.isChecked = solarAlarm.Active

            val textAlpha = if (solarAlarm.Active) 1.0f else 0.45f
            solarAlarmViewHolder.binding.alarmName.alpha = textAlpha
            solarAlarmViewHolder.binding.alarmDateTime.alpha = textAlpha

            solarAlarmViewHolder.binding.alarmToggleSwitch.setOnCheckedChangeListener { _, isChecked ->
                onToggleListener?.onToggle(solarAlarmWithDetails, isChecked)
            }

            val clickListener = android.view.View.OnClickListener {
                onItemClick?.invoke(solarAlarmWithDetails)
            }
            val longClickListener = android.view.View.OnLongClickListener {
                onItemLongClick?.invoke(solarAlarmWithDetails)
                true
            }

            solarAlarmViewHolder.binding.root.setOnClickListener(clickListener)
            solarAlarmViewHolder.binding.alarmCard.setOnClickListener(clickListener)
            solarAlarmViewHolder.binding.root.setOnLongClickListener(longClickListener)
            solarAlarmViewHolder.binding.alarmCard.setOnLongClickListener(longClickListener)

            solarAlarmViewHolder.binding.alarmKebabMenu.setOnClickListener { view ->
                val popup = androidx.appcompat.widget.PopupMenu(view.context, view)
                popup.menuInflater.inflate(com.example.solar_alarm.R.menu.alarm_item_menu, popup.menu)
                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        com.example.solar_alarm.R.id.action_alarm_edit -> {
                            (onEditClick ?: onItemClick)?.invoke(solarAlarmWithDetails)
                            true
                        }
                        com.example.solar_alarm.R.id.action_alarm_delete -> {
                            (onDeleteClick ?: onItemLongClick)?.invoke(solarAlarmWithDetails)
                            true
                        }
                        else -> false
                    }
                }
                popup.show()
            }
        }
        catch (e: Exception)
        {
            e.printStackTrace()
        }
    }

    private fun getShortMonth(month: Month): String
    {
        return when (month)
        {
            Month.JANUARY   -> "Jan"
            Month.FEBRUARY  -> "Feb"
            Month.MARCH     -> "Mar"
            Month.APRIL     -> "Apr"
            Month.MAY       -> "May"
            Month.JUNE      -> "Jun"
            Month.JULY      -> "Jul"
            Month.AUGUST    -> "Aug"
            Month.SEPTEMBER -> "Sep"
            Month.OCTOBER   -> "Oct"
            Month.NOVEMBER  -> "Nov"
            Month.DECEMBER  -> "Dec"
        }
    }

    private fun getShortDay(dayOfWeek: DayOfWeek): String
    {
        return when (dayOfWeek)
        {
            DayOfWeek.MONDAY    -> "Man"
            DayOfWeek.TUESDAY   -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY  -> "Thu"
            DayOfWeek.FRIDAY    -> "Fri"
            DayOfWeek.SATURDAY  -> "Sat"
            DayOfWeek.SUNDAY    -> "Sun"
        }
    }

    override fun getItemCount(): Int = solarAlarms.size

    fun UpdateSolarAlarms(newSolarAlarms: List<SolarAlarmWithDetails>)
    {
        solarAlarms = newSolarAlarms
        notifyDataSetChanged()
    }
}
