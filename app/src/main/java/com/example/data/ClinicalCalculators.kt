package com.example.data

import kotlin.math.pow
import kotlin.math.roundToInt

object ClinicalCalculators {

    data class BmiResult(
        val bmi: Double,
        val category: String,
        val idealWeightKg: Double,
    )

    fun calculateBmi(weightKg: Double, heightCm: Double, isMale: Boolean): BmiResult? {
        if (weightKg <= 0.0 || heightCm <= 30.0) return null
        val hm = heightCm / 100.0
        val bmi = weightKg / (hm * hm)
        val heightInches = heightCm / 2.54
        val ibw = if (isMale) 50.0 + 2.3 * (heightInches - 60.0) else 45.5 + 2.3 * (heightInches - 60.0)
        val category = when {
            bmi < 18.5 -> "Underweight"
            bmi < 25.0 -> "Normal Weight"
            bmi < 30.0 -> "Overweight"
            bmi < 35.0 -> "Obesity Class I"
            bmi < 40.0 -> "Obesity Class II"
            else -> "Obesity Class III"
        }
        return BmiResult(
            bmi = round1(bmi),
            category = category,
            idealWeightKg = round1(ibw.coerceAtLeast(10.0)),
        )
    }

    data class EgfrResult(
        val egfr: Double,
        val stage: String,
    )

    /** CKD-EPI 2021 Race-Free Creatinine Equation */
    fun calculateEgfr(creatinineMgDl: Double, ageYears: Int, isFemale: Boolean): EgfrResult? {
        if (creatinineMgDl <= 0.0 || ageYears < 1) return null
        val kappa = if (isFemale) 0.7 else 0.9
        val alpha = if (isFemale) -0.241 else -0.302
        val ratio = creatinineMgDl / kappa
        val minVal = minOf(ratio, 1.0)
        val maxVal = maxOf(ratio, 1.0)
        val sexFactor = if (isFemale) 1.012 else 1.0
        val egfr = 142.0 * minVal.pow(alpha) * maxVal.pow(-1.200) * 0.9938.pow(ageYears.toDouble()) * sexFactor
        val stage = when {
            egfr >= 90 -> "G1 — Normal or High"
            egfr >= 60 -> "G2 — Mildly Decreased"
            egfr >= 45 -> "G3a — Mild-to-Moderate Decrease"
            egfr >= 30 -> "G3b — Moderate-to-Severe Decrease"
            egfr >= 15 -> "G4 — Severely Decreased"
            else -> "G5 — Kidney Failure"
        }
        return EgfrResult(egfr = round1(egfr), stage = stage)
    }

    data class LipidCalcResult(
        val ldl: Double,
        val vldl: Double,
        val nonHdl: Double,
        val tcHdlRatio: Double,
        val ldlHdlRatio: Double,
        val note: String,
    )

    /** Friedewald Equation */
    fun calculateLipids(totalChol: Double, hdl: Double, triglycerides: Double): LipidCalcResult? {
        if (totalChol <= 0.0 || hdl <= 0.0 || triglycerides <= 0.0) return null
        val vldl = triglycerides / 5.0
        val ldl = totalChol - hdl - vldl
        val nonHdl = totalChol - hdl
        val tcHdl = totalChol / hdl
        val ldlHdl = ldl / hdl
        val note = if (triglycerides > 400.0) {
            "Warning: Triglycerides > 400 mg/dL — Friedewald LDL is inaccurate; use direct LDL assay."
        } else {
            "Valid Friedewald estimation."
        }
        return LipidCalcResult(
            ldl = round1(ldl),
            vldl = round1(vldl),
            nonHdl = round1(nonHdl),
            tcHdlRatio = round2(tcHdl),
            ldlHdlRatio = round2(ldlHdl),
            note = note,
        )
    }

    /** ADAG HbA1c to Estimated Average Glucose (mg/dL) */
    fun hba1cToEag(hba1cPercent: Double): Double? {
        if (hba1cPercent <= 0.0) return null
        return round1(28.7 * hba1cPercent - 46.7)
    }

    fun eagToHba1c(eagMgDl: Double): Double? {
        if (eagMgDl <= 0.0) return null
        return round2((eagMgDl + 46.7) / 28.7)
    }

    /** Albumin-Corrected Calcium (mg/dL) */
    fun calculateCorrectedCalcium(measuredCaMgDl: Double, albuminGDl: Double): Double? {
        if (measuredCaMgDl <= 0.0 || albuminGDl <= 0.0) return null
        return round2(measuredCaMgDl + 0.8 * (4.0 - albuminGDl))
    }

    data class ElectrolyteCalcResult(
        val anionGap: Double,
        val interpretation: String,
    )

    fun calculateAnionGap(na: Double, cl: Double, hco3: Double): ElectrolyteCalcResult? {
        if (na <= 0.0 || cl <= 0.0 || hco3 <= 0.0) return null
        val gap = na - (cl + hco3)
        val note = when {
            gap < 8.0 -> "Low Anion Gap (< 8 mEq/L)"
            gap <= 16.0 -> "Normal Anion Gap (8–16 mEq/L)"
            else -> "Elevated Anion Gap (> 16 mEq/L — investigate metabolic acidosis)"
        }
        return ElectrolyteCalcResult(round1(gap), note)
    }

    data class RbcIndicesResult(
        val mcv: Double,
        val mch: Double,
        val mchc: Double,
        val morphology: String,
    )

    fun calculateRbcIndices(hbGDl: Double, pcvPercent: Double, rbcMill: Double): RbcIndicesResult? {
        if (hbGDl <= 0.0 || pcvPercent <= 0.0 || rbcMill <= 0.0) return null
        val mcv = (pcvPercent * 10.0) / rbcMill
        val mch = (hbGDl * 10.0) / rbcMill
        val mchc = (hbGDl * 100.0) / pcvPercent
        val morph = buildString {
            append(
                when {
                    mcv < 80.0 -> "Microcytic"
                    mcv > 100.0 -> "Macrocytic"
                    else -> "Normocytic"
                }
            )
            append(", ")
            append(
                when {
                    mchc < 32.0 -> "Hypochromic"
                    mchc > 36.0 -> "Hyperchromic"
                    else -> "Normochromic"
                }
            )
        }
        return RbcIndicesResult(
            mcv = round1(mcv),
            mch = round1(mch),
            mchc = round1(mchc),
            morphology = morph,
        )
    }

    /** Cockcroft-Gault Creatinine Clearance (mL/min) */
    fun calculateCockcroftGault(ageYears: Int, weightKg: Double, creatinineMgDl: Double, isFemale: Boolean): Double? {
        if (ageYears < 1 || weightKg <= 0.0 || creatinineMgDl <= 0.0) return null
        val base = ((140.0 - ageYears) * weightKg) / (72.0 * creatinineMgDl)
        return round1(if (isFemale) base * 0.85 else base)
    }

    fun calculateBunCreatinineRatio(ureaMgDl: Double, creatinineMgDl: Double): Pair<Double, String>? {
        if (ureaMgDl <= 0.0 || creatinineMgDl <= 0.0) return null
        val bun = ureaMgDl / 2.1428
        val ratio = bun / creatinineMgDl
        val note = when {
            ratio < 10.0 -> "Low ratio (< 10:1 — intrinsic renal / low protein)"
            ratio <= 20.0 -> "Normal ratio (10:1 – 20:1)"
            else -> "Elevated ratio (> 20:1 — prerenal / dehydration)"
        }
        return round1(ratio) to note
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
