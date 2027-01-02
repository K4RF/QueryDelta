# 예약 목록 조회 전후 비교

[이슈 #1](https://github.com/K4RF/QueryDelta/issues/1)에서 사용하는 합성 입력이다. 예약마다 서로 다른 객실이 연결되어 있고 두 방식이 같은 예약 목록과 객실을 반환한다고 가정한다. 실제 서비스 로그나 DB를 사용하지 않았다.

## 객실 3개로 먼저 검산하기

A는 예약 목록을 읽은 다음 각 객실을 따로 조회한다.

```text
Hibernate: select b.id, b.room_id from booking b order by b.id
Hibernate: select r.id, r.name from room r where r.id = 11
Hibernate: select r.id, r.name from room r where r.id = 12
Hibernate: select r.id, r.name from room r where r.id = 13
```

B는 같은 목록을 읽은 다음 객실 세 개를 한 번에 조회한다.

```text
Hibernate: select b.id, b.room_id from booking b order by b.id
Hibernate: select r.id, r.name from room r where r.id in (11, 12, 13)
```

A는 1 + 3 = 4건, B는 1 + 1 = 2건이다. 기준을 A로 두면 −2건(−50.0%)이다. 방향을 바꾸면 기준이 2건이므로 +2건(+100.0%)이다.

## 객실 100개 정답표

A에 [before.log](before.log), B에 [after.log](after.log)를 넣는다. 두 파일 모두 UTF-8이며 `Hibernate:`로 시작하는 한 줄이 SQL 한 건이다. 일반 로그, bind 행, 제외할 행은 없다.

- A는 첫 줄에 예약 목록 조회를 쓰고 객실 ID 1부터 100까지 오름차순으로 단건 조회를 한 줄씩 쓴다.
- B는 첫 줄을 그대로 복사하고 두 번째 줄에 같은 ID 100개를 모두 담은 `IN` 조회를 한 번 쓴다.

| 패턴 의미 | A 건수 (행) | B 건수 (행) | B − A | 분류 |
| --- | ---: | ---: | ---: | --- |
| 예약 목록 `bookings` | 1 (1) | 1 (1) | 0 | 동일 |
| 객실 단건 `roomById` | 100 (2–101) | 0 | −100 | 삭제 |
| 객실 일괄 `roomsByIds` | 0 | 1 (2) | +1 | 추가 |
| 합계 | 101 | 2 | −99 | −98.0% |

단건 쿼리는 숫자만 다르므로 한 패턴으로 묶는다. `=`와 `IN`은 구분하고 `IN` 목록의 길이도 보존한다. 따라서 각 입력의 고유 패턴은 2개, 합집합은 3개다. [expected.json](expected.json)의 `label`은 수동 대조용 이름이다. 화면의 패턴 번호나 표시 순서에 의존하지 않는다.

- 증감률은 `100 × (B − A) / A`를 소수점 첫째 자리로 반올림한다. 정방향은 −9900 / 101 ≈ −98.0%, 역방향은 +9900 / 2 = +4950.0%다.
- 감소한 것은 로그에 기록된 SQL 건수다. DB 왕복 횟수, 실행 시간, N+1 발생 여부를 이 값만으로 판단하지 않는다.

## 입력을 바꿔 보는 경우

매번 원본에서 다시 시작한다. 아래는 비교기 구현 후 확인할 기대 동작이다.

| 변경 | 기대 결과 |
| --- | --- |
| B를 비우거나 일반 INFO 한 줄만 남긴다 | 유효 SQL이 없어 비교 보류. 비율과 보고서 복사 비활성화 |
| A에 `DEBUG org.hibernate.SQL : select 1`을 한 줄 추가한다 | 한 입력에 두 표식이 섞여 비교 보류. 합산하거나 중복 제거하지 않음 |
| B 끝에 `Hibernate: select 'broken`을 한 줄 추가한다 | 부분 분석. B 유효 2건, 제외 후보 1건. 비율은 숨기고 제외 사유를 표시 |
| A의 마지막 줄을 한 번 더 쓴다 | A 총 102건, 단건 101건, 고유 패턴 2개 유지 |

## 파일 검산

이 디렉터리에서 Python 3로 아래 코드를 실행한다. 고정 입력과 수동 정답의 일치 여부만 확인한다. 실행 시 assert가 활성화되어 있어야 한다.

```python
from pathlib import Path
import json

def lines(name):
    return Path(name).read_text(encoding="utf-8").splitlines()

a, b = lines("before.log"), lines("after.log")
expected = json.loads(Path("expected.json").read_text(encoding="utf-8"))
listing = "Hibernate: select b.id, b.room_id from booking b order by b.id"
room = "Hibernate: select r.id, r.name from room r where r.id "
ids = [str(i) for i in range(1, 101)]
assert a == [listing] + [room + "= " + i for i in ids]
assert b == [listing, room + "in (" + ", ".join(ids) + ")"]
assert expected["case"] == "booking-list-100"
assert (expected["baseline"], expected["candidate"]) == (len(a), len(b))
assert expected["delta"] == len(b) - len(a) == -99
assert expected["percentage"] == round(100 * (len(b) - len(a)) / len(a), 1) == -98.0
rows = expected["patterns"]
assert len(rows) == 3
assert {r["label"]: (r["a"], r["b"]) for r in rows} == {
    "bookings": (1, 1), "roomById": (100, 0), "roomsByIds": (0, 1)
}
print("OK: 101 -> 2 (-99, -98.0%)")
```
