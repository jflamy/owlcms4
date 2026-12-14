# GAMX as a Replacement for Sinclair

GAMX has been the official IWF ranking system since May 2026. This page explains how a GAMX score differs from a Sinclair total, and why GAMX replaces Sinclair. For the list of GAMX variants available in OWLCMS and where to select them, see [Scoring Systems](055-ScoringSystems.md).

## An Adjusted Total vs a Score

### Sinclair: an adjusted total

Sinclair fits a curve to world-record totals by body weight, separately for men and women. The athlete's total is multiplied by a coefficient 10^(A·X²), where X = log₁₀(W/b), W is the athlete's body weight, and A and b are fitted constants. Above body weight b (in practice, for superheavyweights) the coefficient is 1.

The result is a fictitious total in kilograms: an estimate of what the athlete would lift if they weighed b kg. The number has no meaning of its own. It can only be compared with other Sinclair totals of the same sex, computed with the same Olympic cycle of coefficients (Sinclair 2020 cannot be compared with Sinclair 2024).
Most on-line calculators use the 2016 release of coefficients that was computed for the 2020 Olympics (Sinclair 2020).

### GAMX: a score

GAMX does not convert the total into kilograms. It tells where the result stands among elite lifters of the same sex and body weight.

**How the common scale works.** Each result is compared with those of World Championship and Olympic competitors of the same sex and body weight. The score reflects how far the result is above or below the median, taking into account how spread out results are at that body weight. Because the field at this level is competitive at all body weights and for both sexes, the same score means the same standing everywhere.

**What 1000 means.** A woman scoring 1000 is at the median of elite women of her body weight: half do better and half do worse. A man scoring 1000 is at the same position among elite men of his body weight. The kilograms lifted differ, but the relative standing is the same.

**What 100 points mean.** 100 points is one standard deviation. A score of 1100 places an athlete at roughly the top 16% of the elite field at their body weight.

**Example.** In the published snatch example, a 58.9 kg woman snatching 95 kg scores 1068, while a 108.3 kg man snatching 177 kg scores 1055. He lifts far more, but she stands slightly higher relative to her peers.

<div style="break-before: page; page-break-before: always;"></div>

## Sinclair vs GAMX

| Sinclair | GAMX |
| --- | --- |
| Rests on a few exceptional records, some of which may reflect doping | Uses the whole field at World Championships and Olympic Games; attempts to exclude athletes with anti-doping rule violations |
| Favours some body weights over others (tends to favour lighter women and heavier men). | Accounts for how both the typical result and the range of results change with body weight |
| Must be recalculated as records change | Designed to stay stable without regular updates |
| No common scale for men and women | Scores each athlete against their own sex, on the same points scale |
| Total only | Also scores the snatch and the clean & jerk separately |
| Age adjustment added afterwards | Masters version considers age and body weight together |

### 1. Reference data

- **Sinclair:** World records are one-off performances, and exceptional ones can disproportionately influence the fitted parameters. Some records may also reflect doping.
- **GAMX:** Models the whole field at major championships rather than a single best performance per category. For the snatch and clean & jerk models, the data covers 2019 to 2025, the period in which the IWF has partnered with the International Testing Agency (ITA) for its anti-doping program. All athletes with anti-doping rule violations identified through IWF and ITA sanction records were excluded. The same approach was already used for Q-points, the predecessor of GAMX by the same lead author: all competition results of athletes with known doping violations were excluded from its 2017 to 2021 data.

### 2. Body weight bias

- **Sinclair:** Tends to favour lighter women and heavier men. The literature is not fully consistent: the Q-points analysis of medalists found overvaluation at low body weight for both sexes, and in 1997 Batterham and George rated Sinclair the best model for men, but biased for women. Sinclair adjusts only a central curve.
- **GAMX:** Uses a GAMLSS model (Box-Cox Cole-Green distribution) in which body weight affects the median, the spread and the skewness of results.

### 3. Stability over time

- **Sinclair:** Coefficients are re-estimated every Olympic cycle to follow new world records, so the same performance scores differently from one cycle to the next.
- **GAMX:** The authors applied the scoring to results going back to 2000. For seniors (total, 2000 to 2023), the average score stayed within a 100-point band since 2000, and within a 40-point band since 2010, with only a slight narrowing in the spread of scores. Masters scores were similarly checked on 2000 to 2025. The authors expect no need for regular updates, but new results should continue to be monitored, especially for the lightest and heaviest athletes.

### 4. Men and women

- **Sinclair:** Has separate coefficients for men and women, but a woman's Sinclair total cannot be compared with a man's. Q-points has the same limitation.
- **GAMX:** Models each sex separately, then converts the result to points = 1000 + 100 × z-score. Both sexes end up on the same scale.

### 5. Individual lifts

- **Sinclair:** Applies only to the total, as does Q-points.
- **GAMX:** Has separate snatch and clean & jerk models (`GAMX-S`, `GAMX-J`, and the Masters versions `GAMX-SM`, `GAMX-JM`).

### 6. Age

- **Sinclair:** For Masters, an age factor multiplies the Sinclair score (SMHF). This ignores that body weight may matter differently at different ages.
- **GAMX:** The Masters version, `GAMX-M`, models age, body weight and their interaction.

## Data Used by GAMX

- **Total (`GAMX`)**: World Championship and Olympic results from 2017 to 2023.
- **Snatch and clean & jerk (`GAMX-S`, `GAMX-J`)**: World Championship and Olympic results from 2019 to 2025, excluding athletes with anti-doping rule violations.
- **Masters (`GAMX-M`, `GAMX-SM`, `GAMX-JM`)**: Separate coefficients based on World Masters Championships from 2018 to 2025, checked against 2000 to 2025. A Masters 1000 is the median for Masters athletes, so it is not equivalent to a senior 1000.

<!-- TODO confirm whether the 2017-2023 total data set was also cleansed of anti-doping violations; confirmed for the 2019-2025 lift models (Huebner & Lei 2026, section 2.1) and for Q-points 2017-2021 (Huebner et al. 2023); Huebner & Cole 2024 abstract is silent and the full text is paywalled -->

## References

- Huebner M, Lei R. *A Unified Ranking Model for Evaluating Snatch and Clean and Jerk Performances Across Body Mass and Sex.* Sports (Basel), 2026. [doi:10.3390/sports14070294](https://doi.org/10.3390/sports14070294)
- Huebner M, Meltzer DE, Bjarnason Á, Perperoglou A. *Comparison of Olympic-Style Weightlifting Performances of Elite Athletes: Scaling Models Account for Body Mass.* Medicine & Science in Sports & Exercise, 2023. [doi:10.1249/mss.0000000000003252](https://doi.org/10.1249/mss.0000000000003252) ([full text](https://www.ovid.com/jnls/acsm-msse/fulltext/10.1249/mss.0000000000003252~comparison-of-olympic-style-weightlifting-performances-of)). The Q-points paper.
- Huebner M, Cole TJ. *Ranking performances of Olympic-style weightlifters adjusted for body mass on the same scale for both sexes: A novel approach.* Journal of Sports Sciences, 2024; 42: 2124–2130. [doi:10.1080/02640414.2024.2423138](https://doi.org/10.1080/02640414.2024.2423138). The GAMX total paper.
- Huebner M, Lei R, Cole TJ. *Comparing Weightlifting Performances of Masters Athletes Across Age, Body Mass, and Sex From 2000 to 2025.* International Journal of Sports Physiology and Performance, 2026. [doi:10.1123/ijspp.2025-0580](https://doi.org/10.1123/ijspp.2025-0580). The GAMX Masters paper.
- Inside the Games. [Weightlifting: the Q-points method](https://www.insidethegames.biz/articles/weightlifting-q-points-method).
<!-- TODO replace with the article's exact title, author and date -->
