import { useEffect, useRef } from 'react';
import {
  Chart,
  CategoryScale,
  LinearScale,
  BarController,
  BarElement,
  LineController,
  LineElement,
  PointElement,
  Tooltip,
  Legend,
} from 'chart.js';
Chart.register(
  CategoryScale,
  LinearScale,
  BarController,
  BarElement,
  LineController,
  LineElement,
  PointElement,
  Tooltip,
  Legend,
);
export default function TrendChart({ rows, type = 'bar' }) {
  const ref = useRef(null);
  const chartRef = useRef(null);
  useEffect(() => {
    const chart = new Chart(ref.current, {
      type,
      data: {
        labels: [],
        datasets: [
          {
            label: 'Lịch hẹn',
            data: [],
            borderColor: '#1565D8',
            backgroundColor: '#82b7fa',
            borderRadius: 5,
            tension: 0.3,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: { y: { beginAtZero: true, ticks: { precision: 0 } } },
      },
    });
    chartRef.current = chart;
    return () => {
      chartRef.current = null;
      chart.destroy();
    };
  }, [type]);
  useEffect(() => {
    const chart = chartRef.current;
    if (!chart) return;
    chart.data.labels = rows.map((row) => row.date);
    chart.data.datasets[0].data = rows.map((row) => row.count);
    chart.update('none');
  }, [rows, type]);
  return (
    <div className="h-72 w-full rounded-2xl border border-slate-200 bg-white p-4">
      <canvas
        ref={ref}
        role="img"
        aria-label="Biểu đồ số lịch hẹn theo kỳ. Số liệu chi tiết có ở bảng bên dưới."
      />
    </div>
  );
}
