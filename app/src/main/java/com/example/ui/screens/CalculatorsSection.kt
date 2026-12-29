package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ClinicalCalculators
import com.example.ui.theme.LabMonoTextStyle

@Composable
fun CalculatorsSection() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BmiCalculatorCard()
        EgfrCalculatorCard()
        LipidCalculatorCard()
        Hba1cCalculatorCard()
        CorrectedCalciumCard()
        AnionGapCard()
        RbcIndicesCard()
        CockcroftAndBunCard()
    }
}

@Composable
private fun CalcCardShell(title: String, formula: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(formula, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun CalcResultBox(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = LabMonoTextStyle,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun BmiCalculatorCard() {
    var weight by remember { mutableStateOf("70") }
    var height by remember { mutableStateOf("170") }
    var isMale by remember { mutableStateOf(true) }
    val result = ClinicalCalculators.calculateBmi(
        weight.toDoubleOrNull() ?: 0.0,
        height.toDoubleOrNull() ?: 0.0,
        isMale,
    )
    CalcCardShell("BMI & Ideal Body Weight", "WHO BMI • Devine IBW formula") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = weight, onValueChange = { weight = it }, label = { Text("Weight (kg)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = height, onValueChange = { height = it }, label = { Text("Height (cm)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = isMale, onClick = { isMale = true }, label = { Text("Male") })
            FilterChip(selected = !isMale, onClick = { isMale = false }, label = { Text("Female") })
        }
        if (result != null) {
            CalcResultBox("BMI: ${result.bmi} kg/m² (${result.category})\nIdeal Weight: ${result.idealWeightKg} kg")
        }
    }
}

@Composable
private fun EgfrCalculatorCard() {
    var cr by remember { mutableStateOf("1.0") }
    var age by remember { mutableStateOf("45") }
    var isFemale by remember { mutableStateOf(false) }
    val result = ClinicalCalculators.calculateEgfr(
        cr.toDoubleOrNull() ?: 0.0,
        age.toIntOrNull() ?: 0,
        isFemale,
    )
    CalcCardShell("eGFR (CKD-EPI 2021)", "Race-free serum creatinine equation") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = cr, onValueChange = { cr = it }, label = { Text("Creatinine (mg/dL)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = age, onValueChange = { age = it.filter(Char::isDigit) }, label = { Text("Age (yrs)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !isFemale, onClick = { isFemale = false }, label = { Text("Male") })
            FilterChip(selected = isFemale, onClick = { isFemale = true }, label = { Text("Female") })
        }
        if (result != null) {
            CalcResultBox("eGFR: ${result.egfr} mL/min/1.73m²\nStage: ${result.stage}")
        }
    }
}

@Composable
private fun LipidCalculatorCard() {
    var tc by remember { mutableStateOf("195") }
    var hdl by remember { mutableStateOf("48") }
    var tg by remember { mutableStateOf("140") }
    val result = ClinicalCalculators.calculateLipids(
        tc.toDoubleOrNull() ?: 0.0,
        hdl.toDoubleOrNull() ?: 0.0,
        tg.toDoubleOrNull() ?: 0.0,
    )
    CalcCardShell("Friedewald LDL & Lipid Ratios", "LDL = TC − HDL − (TG / 5)") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = tc, onValueChange = { tc = it }, label = { Text("TC") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = hdl, onValueChange = { hdl = it }, label = { Text("HDL") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = tg, onValueChange = { tg = it }, label = { Text("TG") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (result != null) {
            CalcResultBox("LDL: ${result.ldl} | VLDL: ${result.vldl} | Non-HDL: ${result.nonHdl} mg/dL\nTC/HDL: ${result.tcHdlRatio} | LDL/HDL: ${result.ldlHdlRatio}\n${result.note}")
        }
    }
}

@Composable
private fun Hba1cCalculatorCard() {
    var hba1c by remember { mutableStateOf("6.2") }
    var eag by remember { mutableStateOf("") }
    val computedEag = ClinicalCalculators.hba1cToEag(hba1c.toDoubleOrNull() ?: 0.0)
    val computedA1c = ClinicalCalculators.eagToHba1c(eag.toDoubleOrNull() ?: 0.0)
    CalcCardShell("HbA1c ↔ eAG Converter", "ADAG: eAG = 28.7 × HbA1c − 46.7") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = hba1c, onValueChange = { hba1c = it }, label = { Text("HbA1c (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = eag, onValueChange = { eag = it }, label = { Text("Or eAG (mg/dL)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        val text = buildString {
            if (computedEag != null) append("From HbA1c → eAG: $computedEag mg/dL")
            if (computedA1c != null) {
                if (isNotEmpty()) append("\n")
                append("From eAG → HbA1c: $computedA1c %")
            }
        }
        if (text.isNotBlank()) CalcResultBox(text)
    }
}

@Composable
private fun CorrectedCalciumCard() {
    var ca by remember { mutableStateOf("8.4") }
    var alb by remember { mutableStateOf("3.0") }
    val result = ClinicalCalculators.calculateCorrectedCalcium(ca.toDoubleOrNull() ?: 0.0, alb.toDoubleOrNull() ?: 0.0)
    CalcCardShell("Albumin-Corrected Calcium", "Ca_corr = Ca + 0.8 × (4.0 − Albumin)") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = ca, onValueChange = { ca = it }, label = { Text("Calcium (mg/dL)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = alb, onValueChange = { alb = it }, label = { Text("Albumin (g/dL)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (result != null) CalcResultBox("Corrected Calcium: $result mg/dL")
    }
}

@Composable
private fun AnionGapCard() {
    var na by remember { mutableStateOf("140") }
    var cl by remember { mutableStateOf("103") }
    var hco3 by remember { mutableStateOf("24") }
    val result = ClinicalCalculators.calculateAnionGap(
        na.toDoubleOrNull() ?: 0.0,
        cl.toDoubleOrNull() ?: 0.0,
        hco3.toDoubleOrNull() ?: 0.0,
    )
    CalcCardShell("Serum Anion Gap", "AG = Na⁺ − (Cl⁻ + HCO₃⁻)") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = na, onValueChange = { na = it }, label = { Text("Na⁺") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = cl, onValueChange = { cl = it }, label = { Text("Cl⁻") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = hco3, onValueChange = { hco3 = it }, label = { Text("HCO₃⁻") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (result != null) CalcResultBox("Anion Gap: ${result.anionGap} mEq/L\n${result.interpretation}")
    }
}

@Composable
private fun RbcIndicesCard() {
    var hb by remember { mutableStateOf("13.5") }
    var pcv by remember { mutableStateOf("41") }
    var rbc by remember { mutableStateOf("4.6") }
    val result = ClinicalCalculators.calculateRbcIndices(
        hb.toDoubleOrNull() ?: 0.0,
        pcv.toDoubleOrNull() ?: 0.0,
        rbc.toDoubleOrNull() ?: 0.0,
    )
    CalcCardShell("RBC Indices (MCV / MCH / MCHC)", "Wintrobe hematology indices") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = hb, onValueChange = { hb = it }, label = { Text("Hb (g/dL)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = pcv, onValueChange = { pcv = it }, label = { Text("PCV (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = rbc, onValueChange = { rbc = it }, label = { Text("RBC (M)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        if (result != null) {
            CalcResultBox("MCV: ${result.mcv} fL | MCH: ${result.mch} pg | MCHC: ${result.mchc} g/dL\nMorphology: ${result.morphology}")
        }
    }
}

@Composable
private fun CockcroftAndBunCard() {
    var age by remember { mutableStateOf("50") }
    var wt by remember { mutableStateOf("68") }
    var cr by remember { mutableStateOf("1.1") }
    var urea by remember { mutableStateOf("32") }
    var isFemale by remember { mutableStateOf(false) }

    val crcl = ClinicalCalculators.calculateCockcroftGault(
        age.toIntOrNull() ?: 0,
        wt.toDoubleOrNull() ?: 0.0,
        cr.toDoubleOrNull() ?: 0.0,
        isFemale,
    )
    val bunRatio = ClinicalCalculators.calculateBunCreatinineRatio(
        urea.toDoubleOrNull() ?: 0.0,
        cr.toDoubleOrNull() ?: 0.0,
    )
    CalcCardShell("Cockcroft-Gault CrCl & BUN/Cr Ratio", "Renal clearance & urea-creatinine ratio") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = age, onValueChange = { age = it.filter(Char::isDigit) }, label = { Text("Age") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = wt, onValueChange = { wt = it }, label = { Text("Weight kg") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = cr, onValueChange = { cr = it }, label = { Text("Creatinine") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = urea, onValueChange = { urea = it }, label = { Text("Urea mg/dL") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !isFemale, onClick = { isFemale = false }, label = { Text("Male") })
            FilterChip(selected = isFemale, onClick = { isFemale = true }, label = { Text("Female") })
        }
        if (crcl != null || bunRatio != null) {
            CalcResultBox(
                buildString {
                    if (crcl != null) append("CrCl: $crcl mL/min")
                    if (bunRatio != null) {
                        if (isNotEmpty()) append("\n")
                        append("BUN/Cr: ${bunRatio.first}:1 — ${bunRatio.second}")
                    }
                }
            )
        }
    }
}
