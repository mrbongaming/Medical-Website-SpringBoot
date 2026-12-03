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
export default function TrendChart({
  rows,
  type = 'bar',
  valueKey = 'count',
  label = 'Lịch hẹn',
  color = '#1565D8',
  currency = false,
}) {
  const ref = useRef(null);
  const chartRef = useRef(null);
  useEffect(() => {
    const chart = new Chart(ref.current, {
      type,
      data: {
        labels: [],
        datasets: [
          {
            label,
            data: [],
            borderColor: color,
            backgroundColor: currency ? '#99e5d5' : '#82b7fa',
            borderRadius: 5,
            tension: 0.3,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
          legend: { display: false },
          tooltip: {
            callbacks: {
              label: (item) =>
                `${label}: ${currency ? `${Number(item.parsed.y).toLocaleString('vi-VN')} ₫` : item.parsed.y}`,
            },
          },
        },
        scales: {
          y: {
            beginAtZero: true,
            ticks: {
              precision: 0,
              callback: (value) =>
                currency ? `${(Number(value) / 1_000_000).toLocaleString('vi-VN')} tr` : value,
            },
          },
        },
      },
    });
    chartRef.current = chart;
    return () => {
      chartRef.current = null;
      chart.destroy();
    };
  }, [type, label, color, currency]);
  useEffect(() => {
    const chart = chartRef.current;
    if (!chart) return;
    chart.data.labels = rows.map((row) => row.date);
    chart.data.datasets[0].data = rows.map((row) => Number(row[valueKey] || 0));
    chart.update('none');
  }, [rows, valueKey]);
  return (
    <div className="h-72 w-full rounded-2xl border border-slate-200 bg-white p-4">
      <canvas
        ref={ref}
        role="img"
        aria-label={`Biểu đồ ${label.toLowerCase()} theo kỳ. Số liệu chi tiết có ở bảng bên dưới.`}
      />
    </div>
  );
}
