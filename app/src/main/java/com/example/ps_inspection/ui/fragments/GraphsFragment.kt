package com.example.ps_inspection.ui.fragments

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.ps_inspection.R
import com.example.ps_inspection.data.services.GoogleSheetsService
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class GraphsFragment : Fragment() {

    private lateinit var spinnerSection: Spinner
    private lateinit var spinnerEquipment: Spinner
    private lateinit var spinnerParameter: Spinner
    private lateinit var chart: LineChart
    private lateinit var tvTitle: TextView
    private lateinit var tvEmpty: TextView
    private var graphLoadJob: Job? = null

    // ===== ВСЕ ДАННЫЕ =====

    private val sectionList = listOf("ОРУ-35 кВ", "ОРУ-220 кВ", "ОРУ-500 кВ", "АТГ + Реактор", "Здания")

    private val equipmentNamesMap: Map<String, List<String>> = mapOf(
        "ОРУ-35 кВ" to listOf("ТСН", "ТТ-35 2ТСН", "ТТ-35 3ТСН", "В-35 2ТСН", "В-35 3ТСН", "ТН-35"),
        "ОРУ-220 кВ" to listOf("В-220 Мирная", "ТТ-220 Мирная", "В-220 Топаз", "ТТ-220 Топаз", "ОВ-220", "ТТ-220 ОВ", "ТН-220 ОСШ", "В-220 2АТГ", "ТТ-220 2АТГ", "ШСВ-220", "ТТ-220 ШСВ", "В-220 3АТГ", "ТТ-220 3АТГ", "В-220 Орбита", "ТТ-220 Орбита", "В-220 Факел", "ТТ-220 Факел", "В-220 Комета-1", "ТТ-220 Комета-1", "В-220 Комета-2", "ТТ-220 Комета-2", "1ТН-220", "2ТН-220"),
        "ОРУ-500 кВ" to listOf("В-500 Р-500 2С", "В-500 ВШТ-31", "ТТ-500 ВШТ-31", "В-500 ВЛТ-30", "ТТ-500 ВЛТ-30", "В-500 ВШЛ-32", "ТТ-500 ВШЛ-32", "В-500 ВШЛ-21", "ТТ-500 ВШЛ-21", "В-500 ВШТ-22", "ТТ-500 ВШТ-22", "В-500 ВЛТ-20", "ТТ-500 ВЛТ-20", "В-500 ВШТ-11", "ТТ-500 ВШТ-11", "В-500 ВШЛ-12", "ТТ-500 ВШЛ-12", "ТТ-500 Трачуковская", "1ТН-220 Трачуковская", "2ТН-500 Трачуковская", "1ТН-500", "2ТН-500", "ТН-500 СГРЭС-1", "ТН-500 Белозёрная"),
        "АТГ + Реактор" to listOf("2 АТГ ф.С", "2 АТГ ф.В", "2 АТГ ф.А", "АТГ резервная фаза (3АТГ ф.А)", "3 АТГ ф.С", "3 АТГ ф.В", "3 АТГ ф.А", "Р-500 2С ф.С", "Р-500 2С ф.В", "Р-500 2С ф.А"),
        "Здания" to listOf("Компрессорная №1", "Баллоная №1", "Компрессорная №2", "Баллоная №2", "КПЗ ОПУ", "КПЗ-2", "Насосная пожаротушения", "Мастерская по ремонту ВВ", "Артскважина", "Здание артезианской скважины", "Помещение 1 (2) АБ", "Помещение п/этажа №1,2,3")
    )

    private val paramsMap: Map<String, List<Pair<String, List<String>>>> = mapOf(
        "ОРУ-35 кВ|ТСН" to listOf(
            "2ТСН уровень масла" to listOf("ОРУ-35 2ТСН"),
            "3ТСН уровень масла" to listOf("ОРУ-35 3ТСН"),
            "4ТСН уровень масла" to listOf("ОРУ-35 4ТСН")
        ),
        "ОРУ-35 кВ|ТТ-35 2ТСН" to listOf(
            "ф.А уровень масла" to listOf("ОРУ-35 ТТ-35 2ТСН А"),
            "ф.В уровень масла" to listOf("ОРУ-35 ТТ-35 2ТСН В"),
            "ф.С уровень масла" to listOf("ОРУ-35 ТТ-35 2ТСН С")
        ),
        "ОРУ-35 кВ|ТТ-35 3ТСН" to listOf(
            "ф.А уровень масла" to listOf("ОРУ-35 ТТ-35 3ТСН А"),
            "ф.В уровень масла" to listOf("ОРУ-35 ТТ-35 3ТСН В"),
            "ф.С уровень масла" to listOf("ОРУ-35 ТТ-35 3ТСН С")
        ),
        "ОРУ-35 кВ|В-35 2ТСН" to listOf(
            "ф.А продувка" to listOf("ОРУ-35 В-35 2ТСН А"),
            "ф.В продувка" to listOf("ОРУ-35 В-35 2ТСН В"),
            "ф.С продувка" to listOf("ОРУ-35 В-35 2ТСН С")
        ),
        "ОРУ-35 кВ|В-35 3ТСН" to listOf(
            "ф.А продувка" to listOf("ОРУ-35 В-35 3ТСН А"),
            "ф.В продувка" to listOf("ОРУ-35 В-35 3ТСН В"),
            "ф.С продувка" to listOf("ОРУ-35 В-35 3ТСН С")
        ),
        "ОРУ-35 кВ|ТН-35" to listOf(
            "ТН-35 2АТГ уровень масла" to listOf("ТН-35 2АТГ"),
            "ТН-35 3АТГ уровень масла" to listOf("ТН-35 3АТГ")
        ),
        "ОРУ-220 кВ|В-220 Мирная" to listOf(
            "ф.А продувка" to listOf("Мирная прод А"),
            "ф.В продувка" to listOf("Мирная прод В"),
            "ф.С продувка" to listOf("Мирная прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Мирная" to listOf(
            "ф.А уровень масла" to listOf("Мирная ТТ масло А"),
            "ф.В уровень масла" to listOf("Мирная ТТ масло В"),
            "ф.С уровень масла" to listOf("Мирная ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 Топаз" to listOf(
            "ф.А продувка" to listOf("Топаз прод А"),
            "ф.В продувка" to listOf("Топаз прод В"),
            "ф.С продувка" to listOf("Топаз прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Топаз" to listOf(
            "ф.А уровень масла" to listOf("Топаз ТТ масло А"),
            "ф.В уровень масла" to listOf("Топаз ТТ масло В"),
            "ф.С уровень масла" to listOf("Топаз ТТ масло С")
        ),
        "ОРУ-220 кВ|ОВ-220" to listOf(
            "ф.А продувка" to listOf("ОВ прод А"),
            "ф.В продувка" to listOf("ОВ прод В"),
            "ф.С продувка" to listOf("ОВ прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 ОВ" to listOf(
            "ф.А уровень масла" to listOf("ОВ ТТ масло А"),
            "ф.В уровень масла" to listOf("ОВ ТТ масло В"),
            "ф.С уровень масла" to listOf("ОВ ТТ масло С")
        ),
        "ОРУ-220 кВ|ТН-220 ОСШ" to listOf(
            "Уровень масла верх" to listOf("ТН-220 ОСШ верх"),
            "Уровень масла низ" to listOf("ТН-220 ОСШ низ")
        ),
        "ОРУ-220 кВ|В-220 2АТГ" to listOf(
            "ф.А продувка" to listOf("В-220 2АТГ прод А"),
            "ф.В продувка" to listOf("В-220 2АТГ прод В"),
            "ф.С продувка" to listOf("В-220 2АТГ прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 2АТГ" to listOf(
            "ф.А уровень масла" to listOf("2АТГ ТТ масло А"),
            "ф.В уровень масла" to listOf("2АТГ ТТ масло В"),
            "ф.С уровень масла" to listOf("2АТГ ТТ масло С")
        ),
        "ОРУ-220 кВ|ШСВ-220" to listOf(
            "ф.А продувка" to listOf("ШСВ-220 прод А"),
            "ф.В продувка" to listOf("ШСВ-220 прод В"),
            "ф.С продувка" to listOf("ШСВ-220 прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 ШСВ" to listOf(
            "ф.А уровень масла" to listOf("ШСВ ТТ масло А"),
            "ф.В уровень масла" to listOf("ШСВ ТТ масло В"),
            "ф.С уровень масла" to listOf("ШСВ ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 3АТГ" to listOf(
            "ф.А продувка" to listOf("В-220 3АТГ прод А"),
            "ф.В продувка" to listOf("В-220 3АТГ прод В"),
            "ф.С продувка" to listOf("В-220 3АТГ прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 3АТГ" to listOf(
            "ф.А уровень масла" to listOf("3АТГ ТТ масло А"),
            "ф.В уровень масла" to listOf("3АТГ ТТ масло В"),
            "ф.С уровень масла" to listOf("3АТГ ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 Орбита" to listOf(
            "ф.А продувка" to listOf("Орбита прод А"),
            "ф.В продувка" to listOf("Орбита прод В"),
            "ф.С продувка" to listOf("Орбита прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Орбита" to listOf(
            "ф.А уровень масла" to listOf("Орбита ТТ масло А"),
            "ф.В уровень масла" to listOf("Орбита ТТ масло В"),
            "ф.С уровень масла" to listOf("Орбита ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 Факел" to listOf(
            "ф.А продувка" to listOf("Факел прод А"),
            "ф.В продувка" to listOf("Факел прод В"),
            "ф.С продувка" to listOf("Факел прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Факел" to listOf(
            "ф.А уровень масла" to listOf("Факел ТТ масло А"),
            "ф.В уровень масла" to listOf("Факел ТТ масло В"),
            "ф.С уровень масла" to listOf("Факел ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 Комета-1" to listOf(
            "ф.А продувка" to listOf("Комета-1 прод А"),
            "ф.В продувка" to listOf("Комета-1 прод В"),
            "ф.С продувка" to listOf("Комета-1 прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Комета-1" to listOf(
            "ф.А уровень масла" to listOf("Комета-1 ТТ масло А"),
            "ф.В уровень масла" to listOf("Комета-1 ТТ масло В"),
            "ф.С уровень масла" to listOf("Комета-1 ТТ масло С")
        ),
        "ОРУ-220 кВ|В-220 Комета-2" to listOf(
            "ф.А продувка" to listOf("Комета-2 прод А"),
            "ф.В продувка" to listOf("Комета-2 прод В"),
            "ф.С продувка" to listOf("Комета-2 прод С")
        ),
        "ОРУ-220 кВ|ТТ-220 Комета-2" to listOf(
            "ф.А уровень масла" to listOf("Комета-2 ТТ масло А"),
            "ф.В уровень масла" to listOf("Комета-2 ТТ масло В"),
            "ф.С уровень масла" to listOf("Комета-2 ТТ масло С")
        ),
        "ОРУ-220 кВ|1ТН-220" to listOf(
            "ф.А верх уровень масла" to listOf("1ТН-220 верх А"),
            "ф.В верх уровень масла" to listOf("1ТН-220 верх В"),
            "ф.С верх уровень масла" to listOf("1ТН-220 верх С"),
            "ф.А низ уровень масла" to listOf("1ТН-220 низ А"),
            "ф.В низ уровень масла" to listOf("1ТН-220 низ В"),
            "ф.С низ уровень масла" to listOf("1ТН-220 низ С")
        ),
        "ОРУ-220 кВ|2ТН-220" to listOf(
            "ф.А верх уровень масла" to listOf("2ТН-220 верх А"),
            "ф.В верх уровень масла" to listOf("2ТН-220 верх В"),
            "ф.С верх уровень масла" to listOf("2ТН-220 верх С"),
            "ф.А низ уровень масла" to listOf("2ТН-220 низ А"),
            "ф.В низ уровень масла" to listOf("2ТН-220 низ В"),
            "ф.С низ уровень масла" to listOf("2ТН-220 низ С")
        ),
        "ОРУ-500 кВ|В-500 Р-500 2С" to listOf(
            "ф.А I эл. продувка" to listOf("Р-500 2С I А1"),
            "ф.В I эл. продувка" to listOf("Р-500 2С I В1"),
            "ф.С I эл. продувка" to listOf("Р-500 2С I С1"),
            "ф.А II эл. продувка" to listOf("Р-500 2С II А2"),
            "ф.В II эл. продувка" to listOf("Р-500 2С II В2"),
            "ф.С II эл. продувка" to listOf("Р-500 2С II С2")
        ),
        "ОРУ-500 кВ|В-500 ВШТ-31" to listOf(
            "ф.А продувка" to listOf("ВШТ-31 газ А"),
            "ф.В продувка" to listOf("ВШТ-31 газ В"),
            "ф.С продувка" to listOf("ВШТ-31 газ С")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШТ-31" to listOf(
            "ф.А уровень масла" to listOf("ВШТ-31 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШТ-31 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШТ-31 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВЛТ-30" to listOf(
            "ф.А продувка" to listOf("ВЛТ-30 газ А"),
            "ф.В продувка" to listOf("ВЛТ-30 газ В"),
            "ф.С продувка" to listOf("ВЛТ-30 газ С")
        ),
        "ОРУ-500 кВ|ТТ-500 ВЛТ-30" to listOf(
            "ф.А уровень масла" to listOf("ВЛТ-30 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВЛТ-30 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВЛТ-30 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВШЛ-32" to listOf(
            "ф.А I эл. продувка" to listOf("ВШЛ-32 I А1"),
            "ф.В I эл. продувка" to listOf("ВШЛ-32 I В1"),
            "ф.С I эл. продувка" to listOf("ВШЛ-32 I С1"),
            "ф.А II эл. продувка" to listOf("ВШЛ-32 II А2"),
            "ф.В II эл. продувка" to listOf("ВШЛ-32 II В2"),
            "ф.С II эл. продувка" to listOf("ВШЛ-32 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШЛ-32" to listOf(
            "ф.А уровень масла" to listOf("ВШЛ-32 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШЛ-32 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШЛ-32 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВШЛ-21" to listOf(
            "ф.А I эл. продувка" to listOf("ВШЛ-21 I А1"),
            "ф.В I эл. продувка" to listOf("ВШЛ-21 I В1"),
            "ф.С I эл. продувка" to listOf("ВШЛ-21 I С1"),
            "ф.А II эл. продувка" to listOf("ВШЛ-21 II А2"),
            "ф.В II эл. продувка" to listOf("ВШЛ-21 II В2"),
            "ф.С II эл. продувка" to listOf("ВШЛ-21 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШЛ-21" to listOf(
            "ф.А уровень масла" to listOf("ВШЛ-21 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШЛ-21 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШЛ-21 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВШТ-22" to listOf(
            "ф.А I эл. продувка" to listOf("ВШТ-22 I А1"),
            "ф.В I эл. продувка" to listOf("ВШТ-22 I В1"),
            "ф.С I эл. продувка" to listOf("ВШТ-22 I С1"),
            "ф.А II эл. продувка" to listOf("ВШТ-22 II А2"),
            "ф.В II эл. продувка" to listOf("ВШТ-22 II В2"),
            "ф.С II эл. продувка" to listOf("ВШТ-22 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШТ-22" to listOf(
            "ф.А уровень масла" to listOf("ВШТ-22 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШТ-22 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШТ-22 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВЛТ-20" to listOf(
            "ф.А I эл. продувка" to listOf("ВЛТ-20 I А1"),
            "ф.В I эл. продувка" to listOf("ВЛТ-20 I В1"),
            "ф.С I эл. продувка" to listOf("ВЛТ-20 I С1"),
            "ф.А II эл. продувка" to listOf("ВЛТ-20 II А2"),
            "ф.В II эл. продувка" to listOf("ВЛТ-20 II В2"),
            "ф.С II эл. продувка" to listOf("ВЛТ-20 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВЛТ-20" to listOf(
            "ф.А уровень масла" to listOf("ВЛТ-20 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВЛТ-20 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВЛТ-20 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВШТ-11" to listOf(
            "ф.А I эл. продувка" to listOf("ВШТ-11 I А1"),
            "ф.В I эл. продувка" to listOf("ВШТ-11 I В1"),
            "ф.С I эл. продувка" to listOf("ВШТ-11 I С1"),
            "ф.А II эл. продувка" to listOf("ВШТ-11 II А2"),
            "ф.В II эл. продувка" to listOf("ВШТ-11 II В2"),
            "ф.С II эл. продувка" to listOf("ВШТ-11 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШТ-11" to listOf(
            "ф.А уровень масла" to listOf("ВШТ-11 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШТ-11 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШТ-11 ТТ масло С")
        ),
        "ОРУ-500 кВ|В-500 ВШЛ-12" to listOf(
            "ф.А I эл. продувка" to listOf("ВШЛ-12 I А1"),
            "ф.В I эл. продувка" to listOf("ВШЛ-12 I В1"),
            "ф.С I эл. продувка" to listOf("ВШЛ-12 I С1"),
            "ф.А II эл. продувка" to listOf("ВШЛ-12 II А2"),
            "ф.В II эл. продувка" to listOf("ВШЛ-12 II В2"),
            "ф.С II эл. продувка" to listOf("ВШЛ-12 II С2")
        ),
        "ОРУ-500 кВ|ТТ-500 ВШЛ-12" to listOf(
            "ф.А уровень масла" to listOf("ВШЛ-12 ТТ масло А"),
            "ф.В уровень масла" to listOf("ВШЛ-12 ТТ масло В"),
            "ф.С уровень масла" to listOf("ВШЛ-12 ТТ масло С")
        ),
        "ОРУ-500 кВ|ТТ-500 Трачуковская" to listOf(
            "ф.А уровень масла" to listOf("Трачуковская ТТ масло А"),
            "ф.В уровень масла" to listOf("Трачуковская ТТ масло В"),
            "ф.С уровень масла" to listOf("Трачуковская ТТ масло С")
        ),
        "ОРУ-500 кВ|1ТН-220 Трачуковская" to listOf(
            "ф.А уровень масла" to listOf("1ТН-500 каск1 А"),
            "ф.В уровень масла" to listOf("1ТН-500 каск1 В"),
            "ф.С уровень масла" to listOf("1ТН-500 каск1 С")
        ),
        "ОРУ-500 кВ|2ТН-500 Трачуковская" to listOf(
            "ф.А уровень масла" to listOf("1ТН-500 каск2 А"),
            "ф.В уровень масла" to listOf("1ТН-500 каск2 В"),
            "ф.С уровень масла" to listOf("1ТН-500 каск2 С")
        ),
        "ОРУ-500 кВ|1ТН-500" to listOf(
            "1й каскад ф.А, уровень масла" to listOf("1ТН-500 каск3 А"),
            "1й каскад ф.В, уровень масла" to listOf("1ТН-500 каск3 В"),
            "1й каскад ф.С, уровень масла" to listOf("1ТН-500 каск3 С"),
            "2й каскад ф.А, уровень масла" to listOf("1ТН-500 каск4 А"),
            "2й каскад ф.В, уровень масла" to listOf("1ТН-500 каск4 В"),
            "2й каскад ф.С, уровень масла" to listOf("1ТН-500 каск4 С"),
            "3й каскад ф.А, уровень масла" to listOf("2ТН-500 каск1 А"),
            "3й каскад ф.В, уровень масла" to listOf("2ТН-500 каск1 В"),
            "3й каскад ф.С, уровень масла" to listOf("2ТН-500 каск1 С"),
            "4й каскад ф.А, уровень масла" to listOf("2ТН-500 каск2 А"),
            "4й каскад ф.В, уровень масла" to listOf("2ТН-500 каск2 В"),
            "4й каскад ф.С, уровень масла" to listOf("2ТН-500 каск2 С")
        ),
        "ОРУ-500 кВ|2ТН-500" to listOf(
            "1й каскад ф.А, уровень масла" to listOf("2ТН-500 каск3 А"),
            "1й каскад ф.В, уровень масла" to listOf("2ТН-500 каск3 В"),
            "1й каскад ф.С, уровень масла" to listOf("2ТН-500 каск3 С"),
            "2й каскад ф.А, уровень масла" to listOf("2ТН-500 каск4 А"),
            "2й каскад ф.В, уровень масла" to listOf("2ТН-500 каск4 В"),
            "2й каскад ф.С, уровень масла" to listOf("2ТН-500 каск4 С"),
            "3й каскад ф.А, уровень масла" to listOf("СГРЭС-1 каск1 А"),
            "3й каскад ф.В, уровень масла" to listOf("СГРЭС-1 каск1 В"),
            "3й каскад ф.С, уровень масла" to listOf("СГРЭС-1 каск1 С"),
            "4й каскад ф.А, уровень масла" to listOf("СГРЭС-1 каск2 А"),
            "4й каскад ф.В, уровень масла" to listOf("СГРЭС-1 каск2 В"),
            "4й каскад ф.С, уровень масла" to listOf("СГРЭС-1 каск2 С")
        ),
        "ОРУ-500 кВ|ТН-500 СГРЭС-1" to listOf(
            "1й каскад ф.А, уровень масла" to listOf("СГРЭС-1 каск3 А"),
            "1й каскад ф.В, уровень масла" to listOf("СГРЭС-1 каск3 В"),
            "1й каскад ф.С, уровень масла" to listOf("СГРЭС-1 каск3 С"),
            "2й каскад ф.А, уровень масла" to listOf("СГРЭС-1 каск4 А"),
            "2й каскад ф.В, уровень масла" to listOf("СГРЭС-1 каск4 В"),
            "2й каскад ф.С, уровень масла" to listOf("СГРЭС-1 каск4 С"),
            "3й каскад ф.А, уровень масла" to listOf("Трачук 1ТН масло А"),
            "3й каскад ф.В, уровень масла" to listOf("Трачук 1ТН масло В"),
            "3й каскад ф.С, уровень масла" to listOf("Трачук 1ТН масло С"),
            "4й каскад ф.А, уровень масла" to listOf("Трачук 2ТН масло А"),
            "4й каскад ф.В, уровень масла" to listOf("Трачук 2ТН масло В"),
            "4й каскад ф.С, уровень масла" to listOf("Трачук 2ТН масло С")
        ),
        "ОРУ-500 кВ|ТН-500 Белозёрная" to listOf(
            "ф.А уровень масла" to listOf("Белозёрная 2ТН масло А"),
            "ф.В уровень масла" to listOf("Белозёрная 2ТН масло В"),
            "ф.С уровень масла" to listOf("Белозёрная 2ТН масло С")
        ),
        "АТГ + Реактор|2 АТГ ф.С" to listOf(
            "Уровень масла БАК" to listOf("2 АТГ С бак"),
            "Уровень масла РПН" to listOf("2 АТГ С РПН"),
            "Давление во вводе 500кВ" to listOf("2 АТГ С давл500"),
            "Давление во вводе 220кВ" to listOf("2 АТГ С давл220"),
            "Температура масла ТС1" to listOf("2 АТГ С ТС1"),
            "Температура масла ТС2" to listOf("2 АТГ С ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("2 АТГ С насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("2 АТГ С насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("2 АТГ С насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("2 АТГ С насос4")
        ),
        "АТГ + Реактор|2 АТГ ф.В" to listOf(
            "Уровень масла БАК" to listOf("2 АТГ В бак"),
            "Уровень масла РПН" to listOf("2 АТГ В РПН"),
            "Давление во вводе 500кВ" to listOf("2 АТГ В давл500"),
            "Давление во вводе 220кВ" to listOf("2 АТГ В давл220"),
            "Температура масла ТС1" to listOf("2 АТГ В ТС1"),
            "Температура масла ТС2" to listOf("2 АТГ В ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("2 АТГ В насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("2 АТГ В насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("2 АТГ В насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("2 АТГ В насос4")
        ),
        "АТГ + Реактор|2 АТГ ф.А" to listOf(
            "Уровень масла БАК" to listOf("2 АТГ А бак"),
            "Уровень масла РПН" to listOf("2 АТГ А РПН"),
            "Давление во вводе 500кВ" to listOf("2 АТГ А давл500"),
            "Давление во вводе 220кВ" to listOf("2 АТГ А давл220"),
            "Температура масла ТС1" to listOf("2 АТГ А ТС1"),
            "Температура масла ТС2" to listOf("2 АТГ А ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("2 АТГ А насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("2 АТГ А насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("2 АТГ А насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("2 АТГ А насос4")
        ),
        "АТГ + Реактор|АТГ резервная фаза (3АТГ ф.А)" to listOf(
            "Уровень масла БАК" to listOf("АТГ рез бак"),
            "Уровень масла РПН" to listOf("АТГ рез РПН"),
            "Давление во вводе 500кВ" to listOf("АТГ рез давл500"),
            "Давление во вводе 220кВ" to listOf("АТГ рез давл220"),
            "Температура масла ТС1" to listOf("АТГ рез ТС1"),
            "Температура масла ТС2" to listOf("АТГ рез ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("АТГ рез насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("АТГ рез насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("АТГ рез насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("АТГ рез насос4")
        ),
        "АТГ + Реактор|3 АТГ ф.С" to listOf(
            "Уровень масла БАК" to listOf("3 АТГ С бак"),
            "Уровень масла РПН" to listOf("3 АТГ С РПН"),
            "Давление во вводе 500кВ" to listOf("3 АТГ С давл500"),
            "Давление во вводе 220кВ" to listOf("3 АТГ С давл220"),
            "Температура масла ТС1" to listOf("3 АТГ С ТС1"),
            "Температура масла ТС2" to listOf("3 АТГ С ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("3 АТГ С насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("3 АТГ С насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("3 АТГ С насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("3 АТГ С насос4")
        ),
        "АТГ + Реактор|3 АТГ ф.В" to listOf(
            "Уровень масла БАК" to listOf("3 АТГ В бак"),
            "Уровень масла РПН" to listOf("3 АТГ В РПН"),
            "Давление во вводе 500кВ" to listOf("3 АТГ В давл500"),
            "Давление во вводе 220кВ" to listOf("3 АТГ В давл220"),
            "Температура масла ТС1" to listOf("3 АТГ В ТС1"),
            "Температура масла ТС2" to listOf("3 АТГ В ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("3 АТГ В насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("3 АТГ В насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("3 АТГ В насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("3 АТГ В насос4")
        ),
        "АТГ + Реактор|3 АТГ ф.А" to listOf(
            "Уровень масла БАК" to listOf("3 АТГ А бак"),
            "Уровень масла РПН" to listOf("3 АТГ А РПН"),
            "Давление во вводе 500кВ" to listOf("3 АТГ А давл500"),
            "Давление во вводе 220кВ" to listOf("3 АТГ А давл220"),
            "Температура масла ТС1" to listOf("3 АТГ А ТС1"),
            "Температура масла ТС2" to listOf("3 АТГ А ТС2"),
            "1гр. охл. давление в маслонасосе" to listOf("3 АТГ А насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("3 АТГ А насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("3 АТГ А насос3"),
            "4гр. охл. давление в маслонасосе" to listOf("3 АТГ А насос4")
        ),
        "АТГ + Реактор|Р-500 2С ф.С" to listOf(
            "Уровень масла БАК" to listOf("Реактор С бак"),
            "Давление во вводе 500кВ" to listOf("Реактор С давл500"),
            "Температура масла ТС" to listOf("Реактор С ТС"),
            "1гр. охл. давление в маслонасосе" to listOf("Реактор С насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("Реактор С насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("Реактор С насос3"),
            "ТТ нейтрали уровень масла" to listOf("Реактор С ТТ нейтр")
        ),
        "АТГ + Реактор|Р-500 2С ф.В" to listOf(
            "Уровень масла БАК" to listOf("Реактор В бак"),
            "Давление во вводе 500кВ" to listOf("Реактор В давл500"),
            "Температура масла ТС" to listOf("Реактор В ТС"),
            "1гр. охл. давление в маслонасосе" to listOf("Реактор В насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("Реактор В насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("Реактор В насос3"),
            "ТТ нейтрали уровень масла" to listOf("Реактор В ТТ нейтр")
        ),
        "АТГ + Реактор|Р-500 2С ф.А" to listOf(
            "Уровень масла БАК" to listOf("Реактор А бак"),
            "Давление во вводе 500кВ" to listOf("Реактор А давл500"),
            "Температура масла ТС" to listOf("Реактор А ТС"),
            "1гр. охл. давление в маслонасосе" to listOf("Реактор А насос1"),
            "2гр. охл. давление в маслонасосе" to listOf("Реактор А насос2"),
            "3гр. охл. давление в маслонасосе" to listOf("Реактор А насос3"),
            "ТТ нейтрали уровень масла" to listOf("Реактор А ТТ нейтр")
        ),
        "Здания|Компрессорная №1" to listOf(
            "Состояние запорной арматуры" to listOf("Компр1 арматура"),
            "Работоспособность обогрева" to listOf("Компр1 обогрев"),
            "Температура воздуха" to listOf("Компр1 темп")
        ),
        "Здания|Баллоная №1" to listOf(
            "Состояние запорной арматуры" to listOf("Баллон1 арматура"),
            "Работоспособность обогрева" to listOf("Баллон1 обогрев"),
            "Температура воздуха" to listOf("Баллон1 темп")
        ),
        "Здания|Компрессорная №2" to listOf(
            "Состояние запорной арматуры" to listOf("Компр2 арматура"),
            "Работоспособность обогрева" to listOf("Компр2 обогрев"),
            "Температура воздуха" to listOf("Компр2 темп")
        ),
        "Здания|Баллоная №2" to listOf(
            "Состояние запорной арматуры" to listOf("Баллон2 арматура"),
            "Работоспособность обогрева" to listOf("Баллон2 обогрев"),
            "Температура воздуха" to listOf("Баллон2 темп")
        ),
        "Здания|КПЗ ОПУ" to listOf(
            "Состояние запорной арматуры" to listOf("КПЗ ОПУ арматура"),
            "Работоспособность обогрева" to listOf("КПЗ ОПУ обогрев"),
            "Температура воздуха" to listOf("КПЗ ОПУ темп")
        ),
        "Здания|КПЗ-2" to listOf(
            "Состояние запорной арматуры" to listOf("КПЗ-2 арматура"),
            "Работоспособность обогрева" to listOf("КПЗ-2 обогрев"),
            "Температура воздуха" to listOf("КПЗ-2 темп")
        ),
        "Здания|Насосная пожаротушения" to listOf(
            "Состояние запорной арматуры" to listOf("НПТ арматура"),
            "Работоспособность обогрева" to listOf("НПТ обогрев"),
            "Температура воздуха" to listOf("НПТ темп"),
            "Уровень воды" to listOf("НПТ уровень воды")
        ),
        "Здания|Мастерская по ремонту ВВ" to listOf(
            "Работоспособность обогрева" to listOf("Мастерская обогрев"),
            "Температура воздуха" to listOf("Мастерская темп")
        ),
        "Здания|Артскважина" to listOf(
            "Работоспособность обогрева" to listOf("Артскважина обогрев")
        ),
        "Здания|Здание артезианской скважины" to listOf(
            "Работоспособность обогрева" to listOf("Артез скважина обогрев")
        ),
        "Здания|Помещение 1 (2) АБ" to listOf(
            "Работоспособность обогрева" to listOf("Помещ АБ обогрев"),
            "Температура воздуха" to listOf("Помещ АБ темп")
        ),
        "Здания|Помещение п/этажа №1,2,3" to listOf(
            "Работоспособность обогрева" to listOf("Подвал обогрев"),
            "Температура воздуха" to listOf("Подвал темп")
        )
    )



    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_graphs, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        spinnerSection = view.findViewById(R.id.spinnerSection)
        spinnerEquipment = view.findViewById(R.id.spinnerEquipment)
        spinnerParameter = view.findViewById(R.id.spinnerParameter)
        chart = view.findViewById(R.id.chart)
        tvTitle = view.findViewById(R.id.tvTitle)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        val btnShowGraph = view.findViewById<Button>(R.id.btnShowGraph)

        btnShowGraph.setOnClickListener {
            Log.d("GRAPHS_DEBUG", "Кнопка нажата!")
            loadGraph()
        }

        // Настройка спиннера секций
        val sectionAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, sectionList)
        sectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerSection.adapter = sectionAdapter

        spinnerSection.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateEquipmentList()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerEquipment.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateParameterList()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Инициализация
        updateEquipmentList()
        setupChart()
    }

    private fun setupChart() {
        chart.apply {
            legend.isEnabled = false
            description.isEnabled = false
            setBackgroundColor(Color.WHITE)
            setExtraOffsets(20f, 20f, 20f, 20f)
            animateX(800)

            axisLeft.apply {
                textSize = 14f
                textColor = Color.BLACK
                setDrawGridLines(true)
                gridColor = Color.parseColor("#E0E0E0")
                gridLineWidth = 0.5f
                setDrawAxisLine(true)
                axisLineColor = Color.parseColor("#CCCCCC")
                axisLineWidth = 1f
            }

            axisRight.isEnabled = false
            setTouchEnabled(true)
            isDragEnabled = true
            setScaleEnabled(true)
            setPinchZoom(true)
        }
    }

    private fun updateEquipmentList() {
        val section = spinnerSection.selectedItem?.toString()
        if (section.isNullOrEmpty()) return

        val equipmentList = equipmentNamesMap[section] ?: emptyList()

        val equipmentAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, equipmentList)
        equipmentAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerEquipment.adapter = equipmentAdapter

        updateParameterList()
    }

    private fun updateParameterList() {
        val section = spinnerSection.selectedItem?.toString()
        val equipment = spinnerEquipment.selectedItem?.toString()

        if (section.isNullOrEmpty() || equipment.isNullOrEmpty()) {
            val emptyAdapter = ArrayAdapter<String>(requireContext(), android.R.layout.simple_spinner_item, listOf())
            emptyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            spinnerParameter.adapter = emptyAdapter
            return
        }

        val key = "$section|$equipment"
        val params = paramsMap[key]?.map { it.first } ?: emptyList()

        val paramAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, params)
        paramAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerParameter.adapter = paramAdapter

        Log.d("GraphsFragment", "Обновлены параметры для $key: ${params.size} параметров")
    }

    private fun loadGraph() {
        val section = spinnerSection.selectedItem?.toString()
        val equipment = spinnerEquipment.selectedItem?.toString()
        val paramIndex = spinnerParameter.selectedItemPosition

        if (section.isNullOrEmpty() || equipment.isNullOrEmpty()) {
            showEmpty(true)
            return
        }

        val key = "$section|$equipment"
        val params = paramsMap[key]

        if (params.isNullOrEmpty() || paramIndex < 0 || paramIndex >= params.size) {
            showEmpty(true)
            return
        }

        val selectedParam = params[paramIndex]
        val keys = selectedParam.second
        val paramName = selectedParam.first

        // Новый запрос отменяет предыдущий: иначе поздний ответ старого
        // параметра мог перерисовать график поверх только что выбранного.
        graphLoadJob?.cancel()
        graphLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val sheetsService = GoogleSheetsService(requireContext())
                val allData = withContext(Dispatchers.IO) { sheetsService.getAllInspections() }

                if (allData.isNullOrEmpty()) {
                    showEmpty(true)
                    return@launch
                }

                showEmpty(false)

                val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                val dateLabelFormat = SimpleDateFormat("dd.MM", Locale.getDefault())
                val entries = mutableListOf<Entry>()
                val labels = mutableListOf<String>()

                val dataKey = keys.firstOrNull() ?: return@launch

                val sortedData = allData
                    .mapNotNull { row ->
                        val dateStr = row["Дата"] ?: return@mapNotNull null
                        val timeStr = row["Время"] ?: "00:00"
                        val dateTimeStr = "$dateStr $timeStr"
                        val date = try { dateFormat.parse(dateTimeStr) } catch (e: Exception) { null }
                        val raw = row[dataKey]?.replace(",", ".")?.replace(">", "")?.replace("<", "")?.replace("+", "1")?.trim()
                        val value = raw?.toFloatOrNull()

                        val tempRaw = row["t наружного воздуха"]?.replace(",", ".")?.trim()
                        val temperature = if (!tempRaw.isNullOrEmpty() && tempRaw != "-") tempRaw else null

                        if (value != null && date != null) {
                            Triple(date, value, temperature)
                        } else null
                    }
                    .sortedBy { it.first }

                if (sortedData.isEmpty()) {
                    showEmpty(true)
                    return@launch
                }

                sortedData.forEachIndexed { index, (date, value, temperature) ->
                    entries.add(Entry(index.toFloat(), value))
                    val datePart = dateLabelFormat.format(date)
                    val label = if (temperature != null) {
                        val rounded = kotlin.math.round(temperature.toFloat()).toInt()
                        "$datePart ${rounded}°"
                    } else {
                        datePart
                    }
                    labels.add(label)
                }

                val dataSet = LineDataSet(entries, paramName).apply {
                    color = Color.parseColor("#2196F3")
                    setCircleColor(Color.parseColor("#FF6B00"))
                    lineWidth = 3f
                    circleRadius = 6f
                    setDrawCircleHole(false)
                    setDrawValues(true)
                    setValueTextSize(12f)
                    setValueTextColor(Color.BLACK)
                    setDrawFilled(true)
                    fillColor = Color.parseColor("#332196F3")
                    fillAlpha = 80
                    setDrawHighlightIndicators(true)
                    highLightColor = Color.parseColor("#FF6B00")
                }

                chart.xAxis.valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val index = value.toInt()
                        return if (index >= 0 && index < labels.size) labels[index] else ""
                    }
                }

                chart.setExtraBottomOffset(15f)

                chart.xAxis.apply {
                    position = XAxis.XAxisPosition.BOTTOM
                    textSize = 11f
                    labelRotationAngle = -30f
                    labelCount = labels.size.coerceAtMost(6)
                    granularity = 1f
                    setDrawGridLines(true)
                    gridColor = Color.parseColor("#E0E0E0")
                    gridLineWidth = 0.5f
                    setDrawAxisLine(true)
                    axisLineColor = Color.parseColor("#CCCCCC")
                    axisLineWidth = 1f
                }

                val values = sortedData.map { it.second }
                val minValue = values.minOrNull() ?: 0f
                val maxValue = values.maxOrNull() ?: 0f
                val padding = ((maxValue - minValue) * 0.1f).coerceAtLeast(0.5f)

                chart.axisLeft.apply {
                    // Уровень масла может быть отрицательным (до -60), поэтому
                    // нулевая нижняя граница обрезала бы корректные значения.
                    axisMinimum = minValue - padding
                    axisMaximum = maxValue + padding
                    textSize = 12f
                    setDrawGridLines(true)
                    gridColor = Color.parseColor("#E0E0E0")
                    gridLineWidth = 0.5f
                }

                chart.axisRight.isEnabled = false
                chart.data = LineData(dataSet)
                chart.invalidate()

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GRAPHS_DEBUG", "Ошибка загрузки", e)
                showEmpty(true)
            }
        }
    }

    private fun showEmpty(show: Boolean) {
        tvEmpty.visibility = if (show) View.VISIBLE else View.GONE
        chart.visibility = if (show) View.GONE else View.VISIBLE
    }
}
