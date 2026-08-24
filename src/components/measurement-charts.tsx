"use client";

import {
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  ResponsiveContainer,
} from "recharts";
import { formatDateShortIt } from "@/lib/schedule";

export type MeasurementPoint = {
  date: string;
  weightKg: number;
  leanMassPct: number;
  fatMassPct: number;
  waterPct: number;
};

const NEON = "#00ff00";
const GREEN_MID = "#4ade80";
const GREEN_SOFT = "#86efac";

function buildData(measurements: MeasurementPoint[]) {
  return measurements.map((m) => ({
    ...m,
    label: formatDateShortIt(m.date).slice(0, 5), // dd/mm
  }));
}

export function WeightChart({
  measurements,
  print = false,
}: {
  measurements: MeasurementPoint[];
  print?: boolean;
}) {
  const data = buildData(measurements);
  const axis = print ? "#333333" : "#71717a";
  const grid = print ? "#dddddd" : "#27272a";
  const line = print ? "#008800" : NEON;

  return (
    <ResponsiveContainer width="100%" height={220}>
      <LineChart data={data} margin={{ top: 10, right: 12, left: -14, bottom: 0 }}>
        <CartesianGrid strokeDasharray="3 3" stroke={grid} />
        <XAxis dataKey="label" stroke={axis} fontSize={11} tickMargin={6} />
        <YAxis
          stroke={axis}
          fontSize={11}
          domain={["dataMin - 2", "dataMax + 2"]}
          tickFormatter={(v: number) => `${Math.round(v)}`}
        />
        <Tooltip
          contentStyle={
            print
              ? { background: "#fff", border: "1px solid #ccc", borderRadius: 8 }
              : {
                  background: "#09090b",
                  border: "1px solid #27272a",
                  borderRadius: 12,
                  color: "#fff",
                }
          }
          formatter={(value) => [`${value} kg`, "Peso"]}
        />
        <Line
          type="monotone"
          dataKey="weightKg"
          name="Peso (kg)"
          stroke={line}
          strokeWidth={2.5}
          dot={{ r: 4, fill: line, strokeWidth: 0 }}
          activeDot={{ r: 6 }}
          isAnimationActive={!print}
        />
      </LineChart>
    </ResponsiveContainer>
  );
}

export function CompositionChart({
  measurements,
  print = false,
}: {
  measurements: MeasurementPoint[];
  print?: boolean;
}) {
  const data = buildData(measurements);
  const axis = print ? "#333333" : "#71717a";
  const grid = print ? "#dddddd" : "#27272a";
  const colors = print
    ? { lean: "#008800", fat: "#555555", water: "#88aa00" }
    : { lean: NEON, fat: GREEN_SOFT, water: GREEN_MID };

  return (
    <ResponsiveContainer width="100%" height={240}>
      <LineChart data={data} margin={{ top: 10, right: 12, left: -14, bottom: 0 }}>
        <CartesianGrid strokeDasharray="3 3" stroke={grid} />
        <XAxis dataKey="label" stroke={axis} fontSize={11} tickMargin={6} />
        <YAxis
          stroke={axis}
          fontSize={11}
          unit="%"
          domain={[0, 100]}
          ticks={[0, 25, 50, 75, 100]}
        />
        <Tooltip
          contentStyle={
            print
              ? { background: "#fff", border: "1px solid #ccc", borderRadius: 8 }
              : {
                  background: "#09090b",
                  border: "1px solid #27272a",
                  borderRadius: 12,
                  color: "#fff",
                }
          }
          formatter={(value) => `${value}%`}
        />
        <Legend wrapperStyle={{ fontSize: 12 }} />
        <Line
          type="monotone"
          dataKey="leanMassPct"
          name="Massa magra %"
          stroke={colors.lean}
          strokeWidth={2.5}
          dot={{ r: 3, fill: colors.lean, strokeWidth: 0 }}
          isAnimationActive={!print}
        />
        <Line
          type="monotone"
          dataKey="fatMassPct"
          name="Massa grassa %"
          stroke={colors.fat}
          strokeWidth={2}
          strokeDasharray="6 3"
          dot={{ r: 3, fill: colors.fat, strokeWidth: 0 }}
          isAnimationActive={!print}
        />
        <Line
          type="monotone"
          dataKey="waterPct"
          name="Acqua corporea %"
          stroke={colors.water}
          strokeWidth={2}
          strokeDasharray="2 3"
          dot={{ r: 3, fill: colors.water, strokeWidth: 0 }}
          isAnimationActive={!print}
        />
      </LineChart>
    </ResponsiveContainer>
  );
}
