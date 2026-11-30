select StudentData.ed_no, name, class, sum(marks_obtain) as total_of_all
from ScoreCard
         join StudentData ON ScoreCard.ed_no = StudentData.ed_no
where exam_id in (54)
group by StudentData.ed_no
order by total_of_all desc;