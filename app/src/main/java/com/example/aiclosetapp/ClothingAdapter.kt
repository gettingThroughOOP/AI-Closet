package com.example.aiclosetapp

import com.example.aiclosetapp.R
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ClothingAdapter(private var items: List<ClothingItem>) :
    RecyclerView.Adapter<ClothingAdapter.ClothingViewHolder>() {

    inner class ClothingViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.ivClothingImage)
        val name: TextView = view.findViewById(R.id.tvClothingName)
        val category: TextView = view.findViewById(R.id.tvClothingCategory)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ClothingViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_clothing, parent, false)
        return ClothingViewHolder(view)
    }

    override fun onBindViewHolder(holder: ClothingViewHolder, position: Int) {
        val item = items[position]
        holder.name.text = item.name
        holder.category.text = item.category
        holder.image.setImageResource(item.imageResId)
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newItems: List<ClothingItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}