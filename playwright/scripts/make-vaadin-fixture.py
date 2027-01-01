#!/usr/bin/env python3
"""
make-vaadin-fixture.py - build the database of the Vaadin update check from the jury scenarios fixture.

  M1  10:30  finished: every athlete has taken six lifts
  M2  12:30  finished: the six athletes who have unfinished sessions of their own (M2 to M7) in the jury fixture
  V1  14:00  the session of the check: one athlete who has not lifted, the first one by lot number who has no session
             in the jury fixture

The finished sessions have misses, and no athlete without a total. The data is the same on every run.
Prints the last name of the athlete of V1 on standard output.

Usage: python3 playwright/scripts/make-vaadin-fixture.py <out.json>
"""
import json
import sys
from datetime import datetime, timedelta
from pathlib import Path

SOURCE = Path(__file__).resolve().parent.parent / "fixtures" / "jury-scenarios.json"
SESSION = "V1"

GOOD, SPLIT_GOOD = [True, True, True], [True, False, True]
MISS, SPLIT_MISS = [False, False, False], [False, True, False]

# the decisions on three snatches and three clean and jerks, given to the athletes in turn
CAREERS = [
    [GOOD, GOOD, MISS, GOOD, SPLIT_GOOD, MISS],
    [GOOD, MISS, GOOD, GOOD, GOOD, GOOD],
    [GOOD, SPLIT_GOOD, GOOD, GOOD, MISS, MISS],
    [SPLIT_MISS, GOOD, MISS, GOOD, GOOD, SPLIT_MISS],
    [GOOD, GOOD, GOOD, MISS, GOOD, MISS],
]
# the increases after a good lift: from the first to the second attempt, from the second to the third
INCREASES = {"snatch": [3, 2], "cleanJerk": [4, 3]}


def take_lifts(athletes, lift, start):
    """Every athlete takes three attempts, in lifting order (lightest bar first). Returns the time of the end."""
    offset = 0 if lift == "snatch" else 3
    state = {a["id"]: {"weight": int(a[f"{lift}1Declaration"]), "attempt": 1, "best": 0, "last": 0} for a in athletes}
    careers = {a["id"]: CAREERS[i % len(CAREERS)] for i, a in enumerate(athletes)}
    time, turn = start, 0
    while waiting := [a for a in athletes if state[a["id"]]["attempt"] <= 3]:
        athlete = min(waiting, key=lambda a: (state[a["id"]]["weight"], state[a["id"]]["attempt"],
                                              state[a["id"]]["last"], a["startNumber"]))
        s = state[athlete["id"]]
        time, turn = time + timedelta(seconds=70), turn + 1
        n, weight = s["attempt"], s["weight"]
        decisions = careers[athlete["id"]][offset + n - 1]
        good = decisions.count(True) >= 2
        athlete[f"{lift}{n}ActualLift"] = str(weight if good else -weight)
        athlete[f"{lift}{n}Decisions"] = decisions
        athlete[f"{lift}{n}LiftTime"] = time.isoformat()
        if n == 1:
            athlete[f"{lift}1AutomaticProgression"] = "-"
        if good:
            s["best"] = weight
        if n < 3:
            automatic = weight + 1 if good else weight
            s["weight"] = weight + INCREASES[lift][n - 1] if good else weight
            athlete[f"{lift}{n + 1}AutomaticProgression"] = str(automatic)
            athlete[f"{lift}{n + 1}Declaration"] = "" if s["weight"] == automatic else str(s["weight"])
        s["attempt"], s["last"] = n + 1, turn
    return time, {key: s["best"] for key, s in state.items()}


def finish(session, athletes):
    start = datetime.fromisoformat(session["competitionTime"])
    end_of_snatch, snatch = take_lifts(athletes, "snatch", start)
    end, clean_jerk = take_lifts(athletes, "cleanJerk", end_of_snatch + timedelta(minutes=10))
    for athlete in athletes:
        if not snatch[athlete["id"]] or not clean_jerk[athlete["id"]]:
            sys.exit(f"no total for {athlete['lastName']}")
        athlete["total"] = snatch[athlete["id"]] + clean_jerk[athlete["id"]]
    # the Medal Ceremony page offers the sessions that have a time of completion
    session.update(done=True, nbAthletes=len(athletes), nbAttemptedLifts=6 * len(athletes),
                   lastSnatchDecisionTime=end_of_snatch.isoformat(), lastCJDecisionTime=end.isoformat())


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = Path(sys.argv[1])
    data = json.loads(SOURCE.read_text(encoding="utf-8"))
    groups = {g["name"]: g for g in data["groups"]}
    if SESSION in groups:
        sys.exit(f"session {SESSION} is already in {SOURCE}")
    free = sorted((a for a in data["athletes"] if a.get("group") is None and a["gender"] == "M"),
                  key=lambda a: a["lotNumber"])
    if not free:
        sys.exit("no athlete without a session")

    first = sorted((a for a in data["athletes"] if a.get("group") == groups["M1"]["id"]),
                   key=lambda a: a["startNumber"])
    finish(groups["M1"], first)

    # the single-athlete sessions of the jury scenarios become one session again
    single = [groups[f"M{n}"]["id"] for n in range(2, 8)]
    second = sorted((a for a in data["athletes"] if a.get("group") in single), key=lambda a: a["lotNumber"])
    for number, athlete in enumerate(second, start=1):
        athlete.update(group=groups["M2"]["id"], startNumber=number)
    finish(groups["M2"], second)
    data["groups"] = [g for g in data["groups"] if g["id"] not in single[1:]]

    athlete = free[0]
    session = dict(groups["M1"])
    session.update(id=max(g["id"] for g in data["groups"]) + 1, name=SESSION, nbAthletes=1, nbAttemptedLifts=0,
                   done=False, lastSnatchDecisionTime=None, lastCJDecisionTime=None, weighInTime=session["weighInTime"][:11] + "12:00:00",
                   competitionTime=session["competitionTime"][:11] + "14:00:00")
    data["groups"].append(session)
    athlete.update(group=session["id"], startNumber=None)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")

    for name, members in (("M1", first), ("M2", second)):
        print(name, file=sys.stderr)
        for a in members:
            lifts = [a[f"{lift}{n}ActualLift"] for lift in ("snatch", "cleanJerk") for n in (1, 2, 3)]
            print(f"  {a['lastName'] + ', ' + a['firstName']:22} {a['categoryName']}  "
                  + " ".join(f"{lift:>4}" for lift in lifts) + f"  {a['total']}", file=sys.stderr)
    print(f"{SESSION}: {athlete['lastName']}, {athlete['firstName']} {athlete['bodyWeight']:.2f} kg, "
          f"{athlete['categoryName']}, {athlete['snatch1Declaration']}/{athlete['cleanJerk1Declaration']}",
          file=sys.stderr)
    # the run script passes the name to the test
    print(athlete["lastName"])


if __name__ == "__main__":
    main()
